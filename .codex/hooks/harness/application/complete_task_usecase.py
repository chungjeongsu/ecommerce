import re
import sys
from pathlib import Path

from harness.domain.task import TaskStatus
sys.path.insert(0, str(Path(__file__).resolve().parents[4] / ".agents" / "skills" / "github"))

from git_client import GitClient
from github_client import GitHubClient
from harness.persist.sqlite_session_repository import SQLiteSessionRepository


class CompleteTaskUseCase:
    def __init__(self, database):
        self._database = database

    def execute(self, session_id, task_id, cwd, target_branch, merged_pr_number):
        if not session_id or not task_id or not re.fullmatch(r"TASK-[0-9]{3}", task_id):
            raise ValueError("부모 Session ID와 Task ID가 필요합니다.")
        if not target_branch:
            raise ValueError("부모 Branch가 필요합니다.")

        git_client = GitClient()
        repository_path = git_client.get_repository_path(Path(__file__).resolve().parents[4])
        with self._database.transaction() as connection:
            repository = SQLiteSessionRepository(connection)
            session = self._validate_session(repository.find_by_id(session_id))
            task = self._validate_task(session, task_id)
            pr_number = task.pr_number or merged_pr_number
            if task.pr_number is not None and task.pr_number != merged_pr_number:
                raise ValueError("등록된 PR과 병합된 PR이 일치하지 않습니다.")
            task_branch = task.branch
            if not task_branch:
                raise ValueError("등록된 Task Branch가 없습니다.")

        if not git_client.is_same_repository(cwd, repository_path):
            raise ValueError("지정된 Repository가 아닙니다.")
        if git_client.get_worktree_path(cwd) != (repository_path / ".worktree" / task_id).resolve():
            raise ValueError("지정된 Worktree가 아닙니다.")
        if git_client.get_current_branch(cwd) != task_branch:
            raise ValueError("지정된 Branch가 아닙니다.")

        repository_info = GitHubClient.get_repository_info(cwd)
        github_client = GitHubClient(repository_info["nameWithOwner"])
        commit_hash = git_client.get_head_commit(cwd)
        pr = github_client.get_pr(pr_number)
        self._ensure_pr_matches(pr, task_branch, target_branch, commit_hash)
        self._ensure_pr_merged(pr)
        self._ensure_ci_passed(github_client, pr_number)

        with self._database.transaction() as connection:
            repository = SQLiteSessionRepository(connection)
            session = self._validate_session(repository.find_by_id(session_id))
            task = self._validate_task(session, task_id)
            if task.branch != task_branch:
                raise ValueError("등록된 Branch가 변경되었습니다.")
            if task.pr_number is None:
                session.register_pr(task_id, pr_number)
            elif task.pr_number != pr_number:
                raise ValueError("등록된 PR이 변경되었습니다.")
            if task.status != TaskStatus.COMPLETED:
                session.complete_task(task_id)
            repository.save(session)


    # 값 검증===============================================

    def _validate_session(self, session):
        if session is None:
            raise ValueError("존재하지 않는 Session입니다.")
        return session

    def _validate_task(self, session, task_id):
        for task in session.tasks:
            if task.id == task_id:
                return task
        raise ValueError("존재하지 않는 Task입니다.")

    def _ensure_pr_matches(self, pr, task_branch, target_branch, commit_hash):

        if pr["headRefName"] != task_branch:
            raise ValueError("Task Branch가 일치하지 않습니다.")

        if pr["baseRefName"] != target_branch:
            raise ValueError("병합 대상 Branch가 일치하지 않습니다.")

        if pr["headRefOid"] != commit_hash:
            raise ValueError("검증 대상 Commit이 일치하지 않습니다.")

    def _ensure_pr_merged(self, pr):
        if pr["state"] != "MERGED":
            raise ValueError("PR이 병합되지 않았습니다.")

    def _ensure_ci_passed(self, github_client, pr_number):
        if not github_client.is_ci_passed(pr_number):
            raise ValueError("CI 검증을 통과하지 못했습니다.")
