import os

from .publish.handler import handle_publish_session

# 세션 타입별로 분기
def handle_post_tool_use(hook_input):
    session_type = os.environ.get("CODEX_SESSION_TYPE")

    match session_type:
        case "planning":
            return

        case "publish":
            return handle_publish_session(hook_input)

        case "implementation":
            return

        case _:
            return