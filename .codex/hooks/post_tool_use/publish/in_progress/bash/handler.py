import shlex

from .gh_pr_merge import handle_gh_pr_merge


def handle_bash(hook_input, database, session_id, parent_branch, task_id, task):
    command = hook_input.tool_input["command"]
    tokens = parse_command(command)

    match tokens:
        case ["gh", "pr", "merge", *_] | ["gh", "pr", "view", *_]:
            return handle_gh_pr_merge(database, session_id, parent_branch, task_id, task)

        case _:
            return


def parse_command(command: str) -> list[str]:
    try:
        return shlex.split(command)
    except ValueError:
        return []