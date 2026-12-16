import re
from pathlib import Path
from harness.domain.task import TaskStatus
from harness.persist.sqlite_session_repository import SQLiteSessionRepository

class StartTaskUseCase:
    def __init__(self, database, git_client, plan_hash_usecase):
        self._database = database
        self._git_client = git_client
        self._plan_hash_usecase = plan_hash_usecase

    def execute(self, session_id, task_id, branch, cwd, repository_path):
        if not session_id or not task_id or not re.fullmatch(r"TASK-[0-9]{3}", task_id) or not branch:
            raise ValueError("Task 프로세스의 부모 Session ID, Task ID, Branch가 필요합니다.")

        task_number = str(int(task_id.removeprefix("TASK-")))
        self._ensure_repository(cwd, repository_path)
        self._ensure_branch(cwd, branch)
        self._ensure_worktree(cwd, Path(repository_path) / task_number)
        plan_hash = self._plan_hash_usecase.execute(
            session_id, task_id, Path(repository_path) / ".agents" / "output",
        )

        with self._database.transaction() as connection:
            repository = SQLiteSessionRepository(connection)
            session = self._validate_session(repository.find_by_id(session_id))
            if any(task.id == task_id and task.status == TaskStatus.IN_PROGRESS for task in session.tasks):
                session.ensure_task_running(task_id, plan_hash, branch)
                return
            session.start_task(task_id, plan_hash, branch)
            repository.save(session)


    # 값 검증===============================================

    def _validate_session(self, session):
        if session is None:
            raise ValueError("존재하지 않는 Session입니다.")
        return session

    def _ensure_repository(self, cwd, repository_path):
        if not self._git_client.is_same_repository(cwd, repository_path):
            raise ValueError("지정된 Repository가 아닙니다.")

    def _ensure_branch(self, cwd, expected_branch):
        if self._git_client.get_current_branch(cwd) != expected_branch:
            raise ValueError("지정된 Branch가 아닙니다.")

    def _ensure_worktree(self, cwd, expected_worktree):
        if self._git_client.get_worktree_path(cwd) != Path(expected_worktree).resolve():
            raise ValueError("지정된 Worktree가 아닙니다.")
