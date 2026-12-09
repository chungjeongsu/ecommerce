#!/usr/bin/env bash

set -euo pipefail

fail() {
    echo "$1" >&2
    exit 2
}

# Codex Harness로부터 전달받는 Input 형식
# {
#     "session_id": "session-001",
#     "turn_id": "turn-003",
#     "hook_event_name": "PreToolUse",
#     "cwd": "/mnt/c/ecommerce",
#     "tool_name": "Bash",
#     "tool_input": {
#         "command": "git status"
#     }
# }
# apply_patch 시
# {
#     "session_id": "session-001",
#     "turn_id": "turn-003",
#     "hook_event_name": "PreToolUse",
#     "cwd": "/mnt/c/ecommerce",
#     "tool_name": "apply_patch",
#     "tool_input": {
#         "patch": "*** Begin Patch\n*** Add File: .agents/output/update-variant-api/2026-12-09_14-30-00-separate-plans.md\n+# 구현 계획\n*** End Patch"
#     }
# }
input=$(cat) || fail "Hook Input 수신 실패"

# 필요한 JSON 필드 추출
session_id=$(echo "$input" | jq -er '.session_id') || fail "session_id 추출 실패"
cwd=$(echo "$input" | jq -er '.cwd') || fail "cwd 추출 실패"
tool_name=$(echo "$input" | jq -er '.tool_name') || fail "tool_name 추출 실패"

# Session ID 검증
[[ "$session_id" =~ ^[a-zA-Z0-9_-]+$ ]] ||
    fail "잘못된 Session ID"

# 파일 및 디렉터리 경로 정의
utils_file="$cwd/.codex/hooks/lib/plan-utils.sh"

# ================= 승인 없이 허용할 Tool =================

case "$tool_name" in

    # 계획 관리, 사용자 질의, 계획 파일명 생성에 필요한 시각 조회
    update_plan|request_user_input|request_user_input_async|send_user_message_async|clockcurr_time|clock__curr_time|wait|functions.wait)
        exit 0
        ;;

    # 승인 전 허용된 읽기 명령의 출력 대기만 허용한다.
    write_stdin|functions.write_stdin)
        [[ $(echo "$input" | jq -r '.tool_input.chars // ""') == "" ]] && exit 0
        ;;

    # Bash 명령어
    Bash|exec_command|functions.exec_command)
        command=$(echo "$input" | jq -er '(.tool_input.command // .tool_input.cmd) | strings') || fail "command 추출 실패"

        # 읽기 명령으로만 이뤄진 파이프라인을 허용한다.
        if [[ "$command" != *$'\n'* ]] &&
           ! printf '%s' "$command" | grep -q '[;&<>`$\\]' &&
           [[ "$command" != *'--pre'* && "$command" != *'--ext-diff'* &&
              "$command" != *'--output'* && "$command" != *'-exec'* &&
              "$command" != *'-ok'* && "$command" != *'-delete'* &&
              "$command" != *'-fprint'* && "$command" != *'-fls'* &&
              "$command" != *' -i'* ]]; then
            IFS='|' read -r -a parts <<< "$command"
            allowed=true
            for part in "${parts[@]}"; do
                part="${part#"${part%%[![:space:]]*}"}"
                part="${part%"${part##*[![:space:]]}"}"
                case "$part" in
                    pwd|ls|ls\ *|rg\ *|git\ status*|git\ ls-files*|git\ diff*|git\ show*|find\ *|head\ *|sed\ -n\ *|wc\ *|cat\ *|nl\ * ) ;;
                    *) allowed=false; break ;;
                esac
            done
            [[ "$allowed" == true ]] && exit 0
        fi
        ;;

    # 구현 계획 파일 작성 허용
    apply_patch)
        command=$(echo "$input" | jq -er '(.tool_input.command // .tool_input.patch // .tool_input.input // .tool_input) | strings') || fail "Patch 추출 실패"

        # Plan 산출물만 승인 전에 수정할 수 있다. 모든 파일 헤더를 검사해
        # 한 패치에 구현 파일이 섞이는 경우도 차단한다.
        if [[ "$command" == $'*** Begin Patch\n'*$'\n*** End Patch' ]] &&
           printf '%s\n' "$command" | awk '
               /^\*\*\* (Add|Update) File: / {
                   path = substr($0, index($0, "File: ") + 6)
                   if (path !~ /^\.agents\/output\/[a-zA-Z0-9_-]+\/[0-9]{4}-[0-9]{2}-[0-9]{2}_[0-9]{2}-[0-9]{2}-[0-9]{2}-(brainstorming|separate-plans)\.md$/) bad = 1
                   count++
               }
               /^\*\*\* / && !/^\*\*\* (Begin Patch|End Patch|End of File|Add File: |Update File: )/ { bad = 1 }
               END { exit (bad || count == 0) }
           '; then
            exit 0
        fi
        ;;
esac

# ================= 구현 권한 검증 =================

# 승인된 계획만 구현 대상으로 사용한다.
source "$utils_file" || fail "공용 Script 로딩 실패"
output_dir="$cwd/.agents/output"
active_file="$output_dir/active-plan.json"
[[ -f "$active_file" ]] || fail "승인된 구현 계획이 없습니다."
work_dir=$(jq -er '.work_dir | strings' "$active_file") || fail "활성 작업 디렉터리 추출 실패"
filename=$(jq -er '.filename | strings' "$active_file") || fail "활성 계획 파일명 추출 실패"
[[ "$work_dir" =~ ^[a-zA-Z0-9_-]+$ && "$filename" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}_[0-9]{2}-[0-9]{2}-[0-9]{2}-separate-plans\.md$ ]] || fail "활성 계획 경로가 잘못되었습니다."
plan_file="$output_dir/$work_dir/$filename"
[[ -f "$plan_file" ]] || fail "승인된 구현 계획 파일이 없습니다."
latest_plan=$(find_latest_plan "$output_dir")
[[ "$plan_file" == "$latest_plan" ]] || fail "새 구현 계획이 승인되지 않았습니다."
state_file="$(dirname "$plan_file")/approval.json"
[[ -f "$state_file" ]] || fail "승인 기록이 없습니다."

# 모든 Task ID 추출
task_ids=$(list_task_ids "$plan_file") ||
    fail "Task ID 추출 실패"

# 승인 기록 조회
approval_json=$(jq -ces '
    select(length == 1 and (.[0] | type == "object")) | .[0]
' "$state_file") || fail "승인 기록 파싱 실패"
plan_hash=$(sha256sum "$plan_file" | cut -d ' ' -f 1)
[[ $(jq -r '.plan_hash // empty' <<< "$approval_json") == "$plan_hash" ]] || fail "전체 Task 승인 이후 계획이 변경되었습니다."

# 모든 Task 승인 및 Hash 검증
while IFS= read -r task_id; do

    task_hash=$(get_task_hash "$plan_file" "$task_id") ||
        fail "Task Hash 계산 실패: $task_id"

    approved_hash=$(echo "$approval_json" |
        jq -er --arg id "$task_id" '.tasks[$id].hash | strings') ||
        fail "미승인 Task: $task_id"

    [[ "$task_hash" == "$approved_hash" ]] ||
        fail "승인 이후 Task 변경: $task_id"

done <<< "$task_ids"

exit 0
