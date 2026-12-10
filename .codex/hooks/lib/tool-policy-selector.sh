#!/usr/bin/env bash

# 1. Policy 파일 경로 설정
lib_dir=$(dirname "${BASH_SOURCE[0]}")

# 2. Tool별 Policy 로딩
source "$lib_dir/tools/apply-patch-policy.sh" || return 1
source "$lib_dir/tools/bash-policy.sh" || return 1
source "$lib_dir/tools/write-stdin-policy.sh" || return 1


is_tool_allowed() {
    local tool_name="$1"
    local input="$2"

    if [[ "$tool_name" =~ ^(Bash|exec_command|functions\.exec_command)$ ]]; then
        is_bash_allowed "$input"
        return $?
    fi

    if [[ "$tool_name" == "apply_patch" ]]; then
        is_apply_patch_allowed "$input"
        return $?
    fi

    if [[ "$tool_name" =~ ^(write_stdin|functions\.write_stdin)$ ]]; then
        is_write_stdin_allowed "$input"
        return $?
    fi

    return 0
}