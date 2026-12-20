from .planning.handler import handle_planning_status, is_approval_prompt

from harness.persist.database import Database


# 계획 세션의 승인 명령 처리 ===================================================
def handle_planning_session(hook_input):
    if not is_approval_prompt(hook_input.prompt):
        return

    database = Database()
    database.initialize()
    return handle_planning_status(hook_input, database)
