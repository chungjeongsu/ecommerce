#!/usr/bin/env bash

set -euo pipefail

fail() {
  echo "$1" >&2
  exit 2
}

# 아래와 같은 JSON을 Codex Harness에게서 stdin으로 받아온다.
#{
#  "session_id": "session-001",
#  "turn_id": "turn-001",
#  "hook_event_name": "UserPromptSubmit",
#  "prompt": "TASK-001 승인",
#  "cwd": "/mnt/c/ecommerce"
#}
input=$(cat) || fail "Hook Input 수신 실패"

# JSON Parser jq를 이용하여 각 필드 변수에 저장
session_id=$(echo "$input" | jq -er '.session_id') || fail "jq session_id 추출 실패"
turn_id=$(echo "$input" | jq -er '.turn_id') || fail "jq turn_id 추출 실패"
hook_event_name=$(echo "$input" | jq -er '.hook_event_name') || fail "jq hook_event_name 추출 실패"
prompt=$(echo "$input" | jq -er '.prompt') || fail "jq prompt 사용자 메시지 추출 실패"
cwd=$(echo "$input" | jq -er '.cwd') || fail "jq cwd 추출 실패"

# 현재 작업의 최신 계획을 승인 대상으로 사용한다.
task_pattern='^(TASK-[0-9]{3}) 승인$'
all_pattern='^전체 Task 승인$'
if [[ "$prompt" =~ $task_pattern ]]; then
    action=task
    task_id="${BASH_REMATCH[1]}"
elif [[ "$prompt" =~ $all_pattern ]]; then
    action=all
else
    exit 0
fi

# 파일 및 디렉터리 경로 정의 및 공용 스크립트 로딩
utils_file="$cwd/.codex/hooks/lib/plan-utils.sh"

# 공용 script 로딩
source "$utils_file" || fail "공용 Script 로딩 실패"
output_dir="$cwd/.agents/output"
plan_file=$(find_latest_plan "$output_dir")
[[ -n "$plan_file" && -f "$plan_file" ]] || fail "구현 계획 파일이 없습니다."
filename=$(basename "$plan_file")
[[ "$filename" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}_[0-9]{2}-[0-9]{2}-[0-9]{2}-separate-plans\.md$ ]] || fail "구현 계획 파일명이 잘못되었습니다."
state_dir=$(dirname "$plan_file")
work_dir=$(basename "$state_dir")
[[ "$work_dir" =~ ^[a-zA-Z0-9_-]+$ ]] || fail "작업 디렉터리 이름이 잘못되었습니다."
state_file="$state_dir/approval.json"
task_ids=$(list_task_ids "$plan_file") || fail "Task ID 추출 실패"

# 승인 상태 저장 디렉터리 생성
mkdir -p "$state_dir" || fail "승인 상태 디렉터리 생성 실패: $state_dir"

# 동시성 제어 - 락잡기 - 임계 영역=============================
lock_file="$state_dir/approval.lock"
exec 9>"$lock_file" || fail "Lock 파일 열기 실패"
flock -x -w 5 9 || fail "승인 상태 Lock 획득 실패"

# 승인 상태 저장 디렉터리 초기화
if [[ ! -f "$state_file" ]]; then
    echo '{"tasks":{}}' > "$state_file" || fail "승인 상태 파일 생성 실패"
fi

approval_json=$(jq -ces 'select(length == 1 and (.[0] | type == "object")) | .[0]' "$state_file") || fail "승인 기록 파싱 실패"

if [[ "$action" == task ]]; then
    task_hash=$(get_task_hash "$plan_file" "$task_id") || fail "Task가 존재하지 않거나 Hash 계산에 실패했습니다.: $task_id"
    updated_json=$(jq -cn --argjson state "$approval_json" --arg id "$task_id" --arg hash "$task_hash" '$state | .tasks[$id] = {hash: $hash} | del(.plan_hash)') || fail "Task 승인 기록 생성 실패"
else
    while IFS= read -r task_id; do
        task_hash=$(get_task_hash "$plan_file" "$task_id") || fail "Task Hash 계산 실패: $task_id"
        approved_hash=$(jq -er --arg id "$task_id" '.tasks[$id].hash | strings' <<< "$approval_json") || fail "미승인 Task: $task_id"
        [[ "$task_hash" == "$approved_hash" ]] || fail "승인 이후 Task 변경: $task_id"
    done <<< "$task_ids"
    plan_hash=$(sha256sum "$plan_file" | cut -d ' ' -f 1)
    updated_json=$(jq -cn --argjson state "$approval_json" --arg hash "$plan_hash" '$state | .plan_hash = $hash') || fail "전체 승인 기록 생성 실패"
fi

temp_file=$(mktemp "$state_dir/approval.XXXXXX") || fail "임시 파일 생성 실패"
printf '%s\n' "$updated_json" > "$temp_file" || fail "승인 상태 갱신 실패"
mv -f "$temp_file" "$state_file" || fail "승인 상태 파일 교체 실패"

if [[ "$action" == all ]]; then
    active_file="$output_dir/active-plan.json"
    temp_file=$(mktemp "$output_dir/active-plan.XXXXXX") || fail "활성 계획 임시 파일 생성 실패"
    jq -n --arg work_dir "$work_dir" --arg filename "$filename" '{work_dir: $work_dir, filename: $filename}' > "$temp_file" || fail "활성 계획 기록 실패"
    mv -f "$temp_file" "$active_file" || fail "활성 계획 파일 교체 실패"
fi

# 락 풀기 임계 영역=============================
flock -u 9 || fail "Lock 해제 실패"

exit 0
