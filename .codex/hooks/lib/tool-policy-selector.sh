#!/usr/bin/env bash

# 1. Policy 파일 경로 설정
lib_dir=$(dirname "${BASH_SOURCE[0]}")

# 2. 계획 파일 패치 정책 로딩
source "$lib_dir/tools/apply-patch-policy.sh" || return 1


is_tool_allowed() {
    local tool_name="$1"
    local input="$2"

    if [[ "$tool_name" =~ ^(apply_patch|functions\.apply_patch)$ ]]; then
        is_apply_patch_allowed "$input"
        return $?
    fi

    return 0
}
