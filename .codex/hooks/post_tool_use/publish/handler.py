import os

from .in_progress.handler import handle_in_progress_task
from harness.domain.task import TaskStatus
from harness.persist.database import Database
from harness.persist.sqlite_task_repository import SQLiteTaskRepository

# 세션 타입의 상태 별 분기========================================================
def handle_publish_session(hook_input):
    session_id = os.environ["CODEX_PARENT_SESSION_ID"]
    task_id = os.environ["CODEX_TASK_ID"]
    parent_branch = os.environ["CODEX_PARENT_BRANCH"]

    database = Database()
    task = get_task(database, session_id, task_id)

    match task.status:
        case TaskStatus.PENDING_APPROVAL:
            return

        case TaskStatus.APPROVED:
            return

        case TaskStatus.IN_PROGRESS:
            return handle_in_progress_task(hook_input, database, session_id, parent_branch, task_id, task)

        case TaskStatus.COMPLETED:
            return

        case _:
            raise ValueError(f"지원하지 않는 Task 상태: {task.status}")


# Task 조회 ===================================================================
def get_task(database, session_id, task_id):
    with database.transaction() as connection:
        repository = SQLiteTaskRepository(connection)
        task = repository.get_task(session_id, task_id)

        if task is None:
            raise ValueError("존재하지 않는 Task입니다.")

        return task