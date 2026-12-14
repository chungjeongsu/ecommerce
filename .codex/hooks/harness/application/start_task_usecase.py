from pathlib import Path
from persist.sqlite_session_repository import SQLiteSessionRepository

class StartTaskUseCase:
    def __init__(self, database, git_client, plan_hash_usecase):
        self._database = database
        self._git_client = git_client
        self._plan_hash_usecase = plan_hash_usecase

    def execute(self, session_id, task_id, output_path, cwd, expected_branch, expected_worktree, repository_path):
        self._ensure_repository(cwd, repository_path)
        self._ensure_branch(cwd, expected_branch)
        self._ensure_worktree(cwd, expected_worktree)
        plan_hash = self._plan_hash_usecase.execute(session_id, task_id, output_path)

        with self._database.transaction() as connection:
            repository = SQLiteSessionRepository(connection)
            session = self._validate_session(repository.find_by_id(session_id))
            session.start_task(task_id, plan_hash)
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