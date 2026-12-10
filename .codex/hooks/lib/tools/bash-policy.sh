#!/usr/bin/env bash

# {
#     "session_id": "session-001",
#     "turn_id": "turn-003",
#     "hook_event_name": "PreToolUse",
#     "cwd": "/mnt/c/ecommerce",
#     "tool_name": "Bash",
#     "tool_input": {
#         "command": "cat plan.md | wc -l"
#     }
# }
is_bash_allowed() {
    local input="$1"
    local command

    # 1. tool_input의 command 추출
    command=$(jq -er '.tool_input.command | strings' <<< "$input") || return 1

    # 2. command 문법 검증
    is_allowed_bash_syntax "$command" || return 1

    # 3. command 옵션 검증
    is_allowed_bash_options "$command" || return 1

    # 4. 파이프라인 및 개별 명령어 검증
    is_allowed_bash_pipeline "$command" || return 1

    return 0
}

# 허용되지 않은 특수문자 및 명령어 연결 방식 검사
is_allowed_bash_syntax() {
    local command="$1"
    local forbidden='[;&<>`$\\]'
    local empty_segment='(^|[|])[[:space:]]*([|]|$)'

    [[ "$command" != *$'\n'* && ! "$command" =~ $forbidden && ! "$command" =~ $empty_segment ]]
}

# 허용되지 않은 명령어 옵션 검사
is_allowed_bash_options() {
    local command="$1"
    local option
    local -a forbidden_options=(
        '--pre'
        '--ext-diff'
        '--output'
        '-exec'
        '-ok'
        '-delete'
        '-fprint'
        '-fls'
        ' -i'
    )

    for option in "${forbidden_options[@]}"; do
        [[ "$command" != *"$option"* ]] || return 1
    done

    return 0
}

# 파이프라인을 개별 명령어로 분리하여 검증
is_allowed_bash_pipeline() {
    local command="$1"
    local -a parts
    local part

    IFS='|' read -r -a parts <<< "$command" || return 1

    for part in "${parts[@]}"; do
        is_allowed_bash_command "$part" || return 1
    done

    return 0
}

# 허용된 명령어인지 검증
is_allowed_bash_command() {
    local part="$1"
    local pattern='^[[:space:]]*(pwd|ls|git status|git ls-files|git diff|git show)[[:space:]]*$'
    local args_pattern='^[[:space:]]*(ls|rg|git status|git ls-files|git diff|git show|find|head|sed -n|wc|cat|nl)[[:space:]]+[^[:space:]].*$'

    [[ "$part" =~ $pattern || "$part" =~ $args_pattern ]]
}