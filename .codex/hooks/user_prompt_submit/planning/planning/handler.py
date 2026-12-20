import re

from .approve_each_task import handle_approve_each_task
from .approve_all import handle_approve_all


# 명령어 패턴 =================================================================
TASK_APPROVAL_PATTERN = r"\[(TASK-[0-9]{3}) 승인\]"
ALL_APPROVAL_COMMAND = "[전체 승인]"


def is_approval_prompt(prompt):
    return prompt == ALL_APPROVAL_COMMAND or re.fullmatch(TASK_APPROVAL_PATTERN, prompt) is not None


# 명령어별 분기 ===============================================================
def handle_planning_status(hook_input, database):
    match hook_input.prompt:
        case prompt if prompt == ALL_APPROVAL_COMMAND:
            return handle_approve_all(database, hook_input.session_id)

        case prompt if (task_match := re.fullmatch(TASK_APPROVAL_PATTERN, prompt)):
            return handle_approve_each_task(database, hook_input.session_id, task_match.group(1))

        case _:
            return
