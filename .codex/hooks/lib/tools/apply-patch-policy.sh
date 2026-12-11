#!/usr/bin/env bash

#{
#    "session_id": "session-001",
#    "turn_id": "turn-003",
#    "hook_event_name": "PreToolUse",
#    "cwd": "/mnt/c/ecommerce",
#    "tool_name": "apply_patch",
#    "tool_input": {
#        "command": *** Begin Patch\n
                    #*** Add File: plan1.md\n
                    #+Hello\n
                    #*** Add File: plan2.md\n
                    #+World\n
                    #*** End Patch
#    }
#}
is_apply_patch_allowed() {
    local input="$1"
    local patch
    local path
    local cwd

    # 1. tool_input의 command 추출
    patch=$(jq -er '(.tool_input.patch // .tool_input.command) | strings' <<< "$input") || return 1
    cwd=$(jq -er '.cwd | strings' <<< "$input") || return 1

    # 2.  command의 형식 검사
    [[ "$patch" == $'*** Begin Patch\n'*$'\n*** End Patch' ]] || return 1

    # 3. command의 텍스트 검증
    local line
    while IFS= read -r line; do
      is_allowed_patch_operation "$line" || return 1
      done <<< "$patch"

    # 4. 파일 경로 추출
    local paths
    paths=$(extract_file_paths "$patch") || return 1
    [[ -n "$paths" ]] || return 1

    # 5. 파일 경로 검증
    while IFS= read -r path; do
      is_allowed_file_path "$path" "$cwd" ||
        return 1
      done <<< "$paths"

      return 0
}

is_allowed_file_path() {
    local path="$1"
    local cwd="$2"
    local root resolved

    root=$(realpath -m -- "$cwd") || return 1
    if [[ "$path" == /* ]]; then
        resolved=$(realpath -m -- "$path") || return 1
    else
        resolved=$(realpath -m -- "$cwd/$path") || return 1
    fi
    [[ "$resolved" == "$root/"* ]] || return 1
    path="${resolved#"$root/"}"

    local directory='\.agents/output/[a-zA-Z0-9_-]+'
    local date='[0-9]{4}-[0-9]{2}-[0-9]{2}'
    local time='[0-9]{2}-[0-9]{2}-[0-9]{2}'
    local type='(brainstorming|separate-plans)'

    local pattern="^${directory}/${date}_${time}-${type}\.md$"

    [[ "$path" =~ $pattern ]]
}

# 아래 형식의 command 문자열이 아닐 시 1을 반환한다.
is_allowed_patch_operation() {
    local line="$1"

    [[ "$line" == "*** Begin Patch" ||
       "$line" == "*** End Patch" ||
       "$line" == "*** End of File" ||
       "$line" == "*** Add File: "* ||
       "$line" == "*** Update File: "* ||
       "$line" != "*** "* ]]
}


extract_file_paths() {
    local patch="$1"
    local line
    local path
    local pattern='^\*\*\* (Add|Update) File: '

    while IFS= read -r line; do
        [[ "$line" =~ $pattern ]] || continue

        path="${line#*: }" # :까지 모든 문자열 제거 => plan1.md만 남음
        [[ -n "$path" ]] || return 1

        printf '%s\n' "$path"
    done <<< "$patch"

    return 0
}
