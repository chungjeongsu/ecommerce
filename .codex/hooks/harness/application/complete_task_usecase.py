from domain.task import TaskStatus
from infrastructure.persistence.sqlite_session_repository import (SQLiteSessionRepository)


class CompleteTaskUseCase:
    def __init__(self, database, github_client):
        self._database = database
        self._github_client = github_client

    def execute(self, session_id, task_id, pr_number,
                task_branch, target_branch, commit_hash):
        pr = self._github_client.get_pr(pr_number)
        self._ensure_pr_matches(pr, task_branch, target_branch, commit_hash)
        self._ensure_pr_merged(pr)
        self._ensure_ci_passed(pr_number)

        with self._database.transaction() as connection:
            repository = SQLiteSessionRepository(connection)
            session = self._validate_session(repository.find_by_id(session_id))
            task = self._validate_task(session, task_id)
            if task.status == TaskStatus.COMPLETED:
                return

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

    def _ensure_ci_passed(self, pr_number):
        if not self._github_client.is_ci_passed(pr_number):
            raise ValueError("CI 검증을 통과하지 못했습니다.")