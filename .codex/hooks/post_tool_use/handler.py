import os

from .git.handler import handle_git_session

# 세션 타입별로 분기
def handle_post_tool_use(hook_input):
    session_type = os.environ.get("CODEX_SESSION_TYPE")

    match session_type:
        case "planning":
            return

        case "git":
            return handle_git_session(hook_input)

        case "implementation":
            return

        case _:
            return