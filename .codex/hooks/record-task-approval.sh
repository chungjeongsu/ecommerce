#!/usr/bin/env bash

set -euo pipefail

fail() {
    echo "$1" >&2
    exit 2
}

# 1. Hook Input 수신 및 필드 추출
input=$(cat) || fail "Hook Input 수신 실패"
session_id=$(jq -er '.session_id | strings' <<< "$input") || fail "session_id 추출 실패"
prompt=$(jq -er '.prompt | strings' <<< "$input") || fail "prompt 추출 실패"
cwd=$(jq -er '.cwd | strings' <<< "$input") || fail "cwd 추출 실패"

[[ "$session_id" =~ ^[a-zA-Z0-9_-]+$ ]] || fail "잘못된 Session ID"

# 2. 사용자 승인 명령 분석
task_pattern='^\[([a-zA-Z0-9_-]+) (TASK-[0-9]{3}) 승인\]$'
all_pattern='^\[([a-zA-Z0-9_-]+) 전체 승인\]$'

if [[ "$prompt" =~ $task_pattern ]]; then
    action=task
    work_dir="${BASH_REMATCH[1]}"
    task_id="${BASH_REMATCH[2]}"
elif [[ "$prompt" =~ $all_pattern ]]; then
    action=all
    work_dir="${BASH_REMATCH[1]}"
else
    exit 0
fi

# 3. 파일 경로 정의 및 공용 Script 로딩
output_dir="$cwd/.agents/output"
state_file="$output_dir/approval-$session_id.json"
lock_file="$output_dir/approval-$session_id.lock"
utils_file="$cwd/.codex/hooks/lib/plan-utils.sh"

source "$utils_file" || fail "공용 Script 로딩 실패"
[[ -d "$output_dir" ]] || fail "Output 디렉터리가 없습니다."

# ================= 임계 영역 시작 =================

exec 9>>"$lock_file" || fail "Lock 파일 열기 실패"
flock -x -w 5 9 || fail "Lock 획득 실패"

# 4. 해당 작업의 계획 조회
plan_dir="$output_dir/$work_dir"
[[ -d "$plan_dir" ]] || fail "작업 디렉터리가 없습니다."
plan_file=$(find_latest_plan "$plan_dir") || fail "계획 조회 실패"
[[ -n "$plan_file" && -f "$plan_file" ]] || fail "구현 계획 파일이 없습니다."
filename=$(basename "$plan_file")

# 5. 같은 계획에 대한 기존 승인만 사용
approval_json=$(jq -cn --arg session_id "$session_id" --arg work_dir "$work_dir" \
    --arg filename "$filename" '{session_id:$session_id,work_dir:$work_dir,filename:$filename,tasks:{}}')
if [[ -f "$state_file" ]]; then
    saved_json=$(jq -ces 'select(length == 1 and (.[0] | type == "object")) | .[0]' "$state_file") || fail "승인 기록 파싱 실패"
    if jq -e --arg dir "$work_dir" --arg file "$filename" \
        '.work_dir == $dir and .filename == $file and (.tasks | type == "object")' <<< "$saved_json" > /dev/null; then
        approval_json="$saved_json"
    fi
fi

# 7. 모든 Task ID 및 Plan Hash 추출
task_ids=$(list_task_ids "$plan_file") || fail "Task ID 추출 실패"
[[ -n "$task_ids" ]] || fail "구현 계획에 Task가 없습니다."

plan_hash=$(sha256sum "$plan_file" | cut -d ' ' -f 1) || fail "계획 Hash 계산 실패"

# 8. 개별 Task 또는 전체 Task 승인
if [[ "$action" == "task" ]]; then

    # 개별 Task 승인
    task_hash=$(get_task_hash "$plan_file" "$task_id") || fail "Task Hash 계산 실패: $task_id"

    updated_json=$(jq -cn --argjson state "$approval_json" --arg id "$task_id" --arg hash "$task_hash" \
        '$state | .tasks[$id] = {hash: $hash} | del(.plan_hash)') || fail "Task 승인 기록 생성 실패"

else

    # 전체 Task 승인
    while IFS= read -r task_id; do
        task_hash=$(get_task_hash "$plan_file" "$task_id") || fail "Task Hash 계산 실패: $task_id"
        approved_hash=$(jq -er --arg id "$task_id" '.tasks[$id].hash | strings' <<< "$approval_json") || fail "미승인 Task: $task_id"

        [[ "$task_hash" == "$approved_hash" ]] || fail "승인 이후 Task 변경: $task_id"
    done <<< "$task_ids"

    updated_json=$(jq -cn --argjson state "$approval_json" --arg hash "$plan_hash" \
        '$state | .plan_hash = $hash') || fail "전체 승인 기록 생성 실패"

fi

# 9. 승인 처리 도중 계획 변경 여부 확인
current_plan_hash=$(sha256sum "$plan_file" | cut -d ' ' -f 1) || fail "계획 Hash 재계산 실패"
[[ "$plan_hash" == "$current_plan_hash" ]] || fail "승인 처리 도중 구현 계획이 변경되었습니다."

# 10. 승인 상태 저장
temp_file=$(mktemp "$output_dir/approval.XXXXXX") || fail "임시 파일 생성 실패"
trap 'rm -f -- "$temp_file"' EXIT

printf '%s\n' "$updated_json" > "$temp_file" || fail "승인 상태 갱신 실패"
mv -f -- "$temp_file" "$state_file" || fail "승인 상태 파일 교체 실패"

# ================= 임계 영역 종료 =================

exit 0
