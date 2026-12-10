#!/usr/bin/env bash

# {
#     "session_id": "session-001",
#     "turn_id": "turn-003",
#     "hook_event_name": "PreToolUse",
#     "cwd": "/mnt/c/ecommerce",
#     "tool_name": "write_stdin",
#     "tool_input": {
#         "session_id": 12345,
#         "chars": "",
#         "yield_time_ms": 1000
#     }
# }

is_write_stdin_allowed() {
    local input="$1"

    # 1. chars 필드가 빈 문자열인지 검증
    jq -e '.tool_input.chars == ""' <<< "$input" > /dev/null
}