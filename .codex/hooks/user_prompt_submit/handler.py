import os

from .planning.handler import handle_planning_session


# 세션 타입별 분기 =============================================================
def handle_user_prompt_submit(hook_input):
    session_type = os.environ.get("CODEX_SESSION_TYPE")

    match session_type:
        case "planning" | None:
            return handle_planning_session(hook_input)

        case "git":
            return

        case "implementation":
            return

        case _:
            return
