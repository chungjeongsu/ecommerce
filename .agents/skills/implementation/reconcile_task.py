import sys

from harness.application.complete_task_usecase import CompleteTaskUseCase
from harness.application.register_pr_usecase import RegisterPrUseCase
from harness.domain.task import TaskStatus
from harness.persist.database import Database
from harness.persist.sqlite_session_repository import SQLiteSessionRepository


def main(session_id: str, task_id: str, worktree: str, parent_branch: str) -> None:
    database = Database()
    database.initialize()

    with database.transaction() as connection:
        session = SQLiteSessionRepository(connection).find_by_id(session_id)
        if session is None:
            raise ValueError("존재하지 않는 Session입니다.")
        task = next((task for task in session.tasks if task.id == task_id), None)
        if task is None:
            raise ValueError("존재하지 않는 Task입니다.")
        if task.status == TaskStatus.COMPLETED:
            return
        if task.status != TaskStatus.IN_PROGRESS:
            raise ValueError("실행 중인 Task가 아닙니다.")
        pr_number = task.pr_number

    if pr_number is None:
        RegisterPrUseCase(database).execute(session_id, task_id, worktree)
    CompleteTaskUseCase(database).execute(session_id, task_id, worktree, parent_branch)


if __name__ == "__main__":
    if len(sys.argv) != 5:
        raise SystemExit("사용법: reconcile_task.py SESSION_ID TASK_ID WORKTREE PARENT_BRANCH")
    main(*sys.argv[1:])