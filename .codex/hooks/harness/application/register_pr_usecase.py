import re
from pathlib import Path

from harness.infra.git_client import GitClient
from harness.infra.github_client import GitHubClient
from harness.persist.sqlite_session_repository import SQLiteSessionRepository


class RegisterPrUseCase:
    def __init__(self, database):
        self._database = database

    def execute(self, session_id, task_id, cwd):
        if not session_id or not task_id or not re.fullmatch(r"TASK-[0-9]{3}", task_id):
            raise ValueError("부모 Session ID와 Task ID가 필요합니다.")

        with self._database.transaction() as connection:
            session = SQLiteSessionRepository(connection).find_by_id(session_id)
            if session is None:
                raise ValueError("존재하지 않는 Session입니다.")
            task = next((task for task in session.tasks if task.id == task_id), None)
            if task is None or not task.branch:
                raise ValueError("실행 중인 Task Branch가 없습니다.")
            expected_branch = task.branch

        git_client = GitClient()
        repository_path = git_client.get_repository_path(Path(__file__).resolve().parents[4])
        task_number = str(int(task_id.removeprefix("TASK-")))
        if not git_client.is_same_repository(cwd, repository_path):
            raise ValueError("지정된 Repository가 아닙니다.")
        if git_client.get_worktree_path(cwd) != (repository_path / task_number).resolve():
            raise ValueError("지정된 Worktree가 아닙니다.")
        branch = git_client.get_current_branch(cwd)
        if branch != expected_branch:
            raise ValueError("지정된 Branch가 아닙니다.")

        repository_name = GitHubClient.get_repository_info(cwd)["nameWithOwner"]
        github_client = GitHubClient(repository_name)
        commit_hash = git_client.get_head_commit(cwd)
        try:
            pr = github_client.get_branch_pr(branch)
        except RuntimeError:
            pr_number = github_client.find_merged_pr(branch, commit_hash)
            pr = github_client.get_pr(pr_number)
        if pr["headRefName"] != branch or pr["headRefOid"] != commit_hash:
            raise ValueError("현재 Branch와 Commit의 PR이 아닙니다.")

        with self._database.transaction() as connection:
            repository = SQLiteSessionRepository(connection)
            session = repository.find_by_id(session_id)
            if session is None:
                raise ValueError("존재하지 않는 Session입니다.")

            session.register_pr(task_id, pr["number"])
            repository.save(session)
