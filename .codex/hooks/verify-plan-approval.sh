#!/usr/bin/env bash

set -euo pipefail

fail() {
    echo "$1" >&2
    exit 2
}

# 1. Codex Harness로부터 Input 수신
input=$(cat) || fail "Hook Input 수신 실패"

# 2. 필요한 JSON 필드 추출
session_id=$(jq -er '.session_id' <<< "$input") || fail "session_id 추출 실패"
cwd=$(jq -er '.cwd' <<< "$input") || fail "cwd 추출 실패"
tool_name=$(jq -er '.tool_name' <<< "$input") || fail "tool_name 추출 실패"

# 3. Session ID 검증
[[ "$session_id" =~ ^[a-zA-Z0-9_-]+$ ]] || fail "잘못된 Session ID"

# 4. 공용 Script 경로 정의
lib_dir="$cwd/.codex/hooks/lib"
utils_file="$lib_dir/plan-utils.sh"
selector_file="$lib_dir/tool-policy-selector.sh"

# ================= Tool 정책 검증 =================
# Tool Policy Selector 로딩
source "$selector_file" || fail "Tool Policy Selector 로딩 실패"

# 승인 없이 실행 가능한 Tool인지 검증
if is_tool_allowed "$tool_name" "$input"; then
    exit 0
fi
# ================= 구현 권한 검증 =================

# 1. 공용 Script 로딩
source "$utils_file" || fail "공용 Script 로딩 실패"

# 2. 세션의 승인 기록 조회
output_dir="$cwd/.agents/output"
state_file=$(find "$output_dir" -mindepth 2 -maxdepth 2 -type f -name "approval-$session_id.json") || fail "승인 기록 조회 실패"
if [[ -z "$state_file" ]]; then
    attempted_command=$(jq -r '(.tool_input.command // .tool_input.cmd // "") | strings' <<< "$input")
    attempted_command="${attempted_command//$'\n'/ }"
    fail "승인 전 허용되지 않은 호출: $tool_name ${attempted_command:0:160}"
fi
[[ "$state_file" != *$'\n'* ]] || fail "같은 Session의 승인 기록이 여러 개입니다."
approval_json=$(jq -ces 'select(length == 1 and (.[0] | type == "object")) | .[0]' "$state_file") || fail "승인 기록 파싱 실패"
work_dir=$(jq -er '.work_dir | strings' <<< "$approval_json") || fail "작업 디렉터리 추출 실패"
filename=$(jq -er '.filename | strings' <<< "$approval_json") || fail "계획 파일명 추출 실패"
owner_session_id=$(jq -er '.session_id | strings' <<< "$approval_json") || fail "승인 Session 조회 실패"
[[ "$owner_session_id" == "$session_id" ]] || fail "다른 Session의 승인 기록입니다."

# 3. 활성 구현 계획 경로 검증
work_dir_pattern='^[a-zA-Z0-9_-]+$'
filename_pattern='^[0-9]{4}-[0-9]{2}-[0-9]{2}_[0-9]{2}-[0-9]{2}-[0-9]{2}-separate-plans\.md$'
[[ "$work_dir" =~ $work_dir_pattern && "$filename" =~ $filename_pattern ]] || fail "활성 계획 경로가 잘못되었습니다."
[[ "$state_file" == "$output_dir/$work_dir/approval-$session_id.json" ]] || fail "승인 기록 경로가 잘못되었습니다."
plan_file="$output_dir/$work_dir/$filename"
[[ -f "$plan_file" ]] || fail "승인된 구현 계획 파일이 없습니다."

# 4. 최신 구현 계획인지 검증
latest_plan=$(find_latest_plan "$output_dir/$work_dir") || fail "최신 구현 계획 조회 실패"
[[ "$plan_file" == "$latest_plan" ]] || fail "새 구현 계획이 승인되지 않았습니다."

# 5. 전체 구현 계획 Hash 검증
plan_hash=$(sha256sum "$plan_file" | cut -d ' ' -f 1) || fail "구현 계획 Hash 계산 실패"
approved_plan_hash=$(jq -er '.plan_hash | strings' <<< "$approval_json") || fail "전체 Task 승인 기록이 없습니다."
[[ "$approved_plan_hash" == "$plan_hash" ]] || fail "전체 Task 승인 이후 계획이 변경되었습니다."

# 6. 모든 Task ID 추출
task_ids=$(list_task_ids "$plan_file") || fail "Task ID 추출 실패"
[[ -n "$task_ids" ]] || fail "구현 계획에 Task가 없습니다."

# 7. 모든 Task 승인 및 Hash 검증
while IFS= read -r task_id; do
    task_hash=$(get_task_hash "$plan_file" "$task_id") || fail "Task Hash 계산 실패: $task_id"
    approved_hash=$(jq -er --arg id "$task_id" '.tasks[$id].hash | strings' <<< "$approval_json") || fail "미승인 Task: $task_id"
    [[ "$task_hash" == "$approved_hash" ]] || fail "승인 이후 Task 변경: $task_id"
done <<< "$task_ids"

# 8. Tool 실행 허용
exit 0
