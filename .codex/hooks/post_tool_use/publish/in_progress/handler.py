from .bash.handler import handle_bash

def handle_in_progress_task(hook_input, database, session_id, parent_branch, task_id, task):
    match hook_input.tool_name:
        case "Bash":
            return handle_bash(hook_input, database, session_id, parent_branch, task_id, task)

        case _:
            return