#!/usr/bin/env bash

set -euo pipefail

repo_root=$(git rev-parse --show-toplevel)
fixture=$(mktemp -d)
mkdir -p "$fixture/.codex/hooks/lib" "$fixture/.agents/output/update-variant-api"
cp "$repo_root/.codex/hooks/verify-plan-approval.sh" "$fixture/.codex/hooks/"
cp "$repo_root/.codex/hooks/record-task-approval.sh" "$fixture/.codex/hooks/"
cp -R "$repo_root/.codex/hooks/lib/." "$fixture/.codex/hooks/lib/"

plan="$fixture/.agents/output/update-variant-api/2026-12-09_14-30-00-separate-plans.md"
cat > "$plan" <<'PLAN'
# Variant 수정 계획

| ID | 사용자 승인 |
|---|---|
| TASK-001 | [ ] |

## TASK-001. Variant 수정

- 가격을 변경한다.
PLAN

hook_input() {
    jq -cn --arg cwd "$fixture" --arg tool "$1" --arg command "$2" \
        '{session_id:"plan-session",cwd:$cwd,tool_name:$tool,tool_input:{command:$command}}'
}

approval_input() {
    jq -cn --arg cwd "$fixture" --arg session "$1" --arg prompt "$2" \
        '{session_id:$session,turn_id:"turn-1",hook_event_name:"UserPromptSubmit",cwd:$cwd,prompt:$prompt}'
}

expect_allowed() {
    if ! "$@"; then
        echo "허용되어야 하는 작업이 차단되었습니다: $*" >&2
        exit 1
    fi
}

expect_blocked() {
    if "$@" > /dev/null 2>&1; then
        echo "차단되어야 하는 작업이 허용되었습니다: $*" >&2
        exit 1
    fi
}

verify="$fixture/.codex/hooks/verify-plan-approval.sh"
record="$fixture/.codex/hooks/record-task-approval.sh"

expect_allowed bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(hook_input request_user_input_async '')" "$verify"
expect_allowed bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(hook_input exec_command 'rg --files | rg Variant | head -10')" "$verify"
expect_allowed bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(hook_input exec_command "rg --files src/main src/test | rg '(product|user|migration|application.yml)'")" "$verify"
expect_allowed bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(hook_input Bash "rg --files src/main src/test | rg '(product|user|migration|application.yml)'")" "$verify"
expect_allowed bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(hook_input Bash 'date +%Y-%m-%d_%H-%M-%S')" "$verify"
expect_allowed bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(jq -cn --arg cwd "$fixture" '{session_id:"plan-session",cwd:$cwd,tool_name:"functions.exec_command",tool_input:{cmd:"rg --files"}}')" "$verify"
expect_allowed bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(hook_input exec_command 'mkdir -p .agents/output/create-product-api')" "$verify"
expect_allowed bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(hook_input exec_command 'mkdir -p src/main/java')" "$verify"
expect_allowed bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(jq -cn --arg cwd "$fixture" --arg patch $'*** Begin Patch\n*** Add File: .agents/output/update-variant-api/2026-12-09_14-30-00-separate-plans.md\n+# 계획\n*** End Patch' '{session_id:"plan-session",cwd:$cwd,tool_name:"functions.apply_patch",tool_input:{patch:$patch}}')" "$verify"
expect_allowed bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(jq -cn --arg cwd "$fixture" --arg path "$plan" '{session_id:"plan-session",cwd:$cwd,tool_name:"apply_patch",tool_input:{command:("*** Begin Patch\n*** Add File: " + $path + "\n+# 계획\n*** End Patch")}}')" "$verify"
expect_blocked bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(jq -cn --arg cwd "$fixture" '{session_id:"plan-session",cwd:$cwd,tool_name:"apply_patch",tool_input:{command:"*** Begin Patch\n*** Add File: /tmp/other/2026-12-09_14-30-00-separate-plans.md\n+# 계획\n*** End Patch"}}')" "$verify"
expect_allowed bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(hook_input exec_command 'rg --files | touch forbidden')" "$verify"
blocked_message=$(printf '%s' "$(hook_input apply_patch $'*** Begin Patch\n*** Add File: src/Variant.java\n+class Variant {}\n*** End Patch')" | bash "$verify" 2>&1) && exit 1
[[ "$blocked_message" == *'apply_patch'* ]]
expect_blocked bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(hook_input apply_patch $'*** Begin Patch\n*** Add File: src/Variant.java\n+class Variant {}\n*** End Patch')" "$verify"
expect_blocked bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(approval_input plan-session '[update-variant-api 전체 승인]')" "$record"

expect_allowed bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(approval_input plan-session '[update-variant-api TASK-001 승인]')" "$record"
[[ -f "$fixture/.agents/output/update-variant-api/approval-plan-session.json" ]]
sed -i 's/\[ \]/[x]/' "$plan"
expect_allowed bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(approval_input plan-session '[update-variant-api 전체 승인]')" "$record"
expect_allowed bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(jq -cn --arg cwd "$fixture" '{session_id:"plan-session",cwd:$cwd,tool_name:"apply_patch",tool_input:{command:"*** Begin Patch\n*** Add File: src/Variant.java\n+class Variant {}\n*** End Patch"}}')" "$verify"

cp "$plan" "$fixture/approved-plan-copy.md"
printf '\n- 추가 변경\n' >> "$plan"
expect_blocked bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(hook_input apply_patch 'implementation')" "$verify"

cp "$fixture/approved-plan-copy.md" "$plan"
expect_allowed bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(hook_input apply_patch 'implementation')" "$verify"
expect_blocked bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(jq -cn --arg cwd "$fixture" '{session_id:"other-session",cwd:$cwd,tool_name:"apply_patch",tool_input:{command:"implementation"}}')" "$verify"
new_plan="$fixture/.agents/output/update-variant-api/2026-12-09_15-00-00-separate-plans.md"
cp "$plan" "$new_plan"
expect_blocked bash -c 'printf "%s" "$1" | bash "$2"' _ \
    "$(hook_input apply_patch 'implementation')" "$verify"

echo "plan approval hook tests passed"
