import hashlib
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from harness.application.approve_task_usecase import ApproveTaskUseCase
from harness.application.start_task_usecase import StartTaskUseCase
from harness.domain.session import Session, SessionStatus
from harness.domain.task import Task, TaskStatus
from harness.persist.database import Database
from harness.persist.sqlite_session_repository import SQLiteSessionRepository

import reconcile_task


class WorkflowTest(unittest.TestCase):
    def setUp(self):
        self.temp_dir = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp_dir.cleanup)
        self.root = Path(self.temp_dir.name)
        self.database = Database()
        self.database._path = self.root / "sessions.sqlite3"
        self.database.initialize()

        with self.database.transaction() as connection:
            session = Session.create("session-001", "상품 등록")
            session.register_tasks([Task.create("TASK-001", session.id, "상품 등록")])
            SQLiteSessionRepository(connection).save(session)

    def test_changed_plan_can_be_approved_again_while_planning(self):
        output_path = self.root / "output"
        plan_dir = output_path / "session-001"
        plan_dir.mkdir(parents=True)
        plan = plan_dir / "TASK-001-add-product-api.md"
        header = "# 상품 등록 구현 계획\n\n## 작업 정보\n- task_id: TASK-001\n- depends_on: []\n\n## 목적\n"
        usecase = ApproveTaskUseCase(self.database)

        plan.write_text(header + "첫 번째 내용\n", encoding="utf-8")
        usecase.execute("session-001", "TASK-001", output_path)
        plan.write_text(header + "수정한 내용\n", encoding="utf-8")
        usecase.execute("session-001", "TASK-001", output_path)

        with self.database.transaction() as connection:
            session = SQLiteSessionRepository(connection).find_by_id("session-001")
            self.assertEqual(session.tasks[0].status, TaskStatus.APPROVED)
            self.assertEqual(session.tasks[0].plan_hash, hashlib.sha256(plan.read_bytes()).hexdigest())

    def test_reconcile_recovers_merged_pr_with_named_branch(self):
        branch = "v1/feat/task-001-add-product-api"
        with self.database.transaction() as connection:
            repository = SQLiteSessionRepository(connection)
            session = repository.find_by_id("session-001")
            session.approve_task("TASK-001", "approved-hash")
            session.change_status_to_implementation()
            session.start_task("TASK-001", "approved-hash", branch)
            repository.save(session)

        repository_path = Path(__file__).resolve().parents[4]
        worktree = repository_path / ".worktree" / "TASK-001"

        class FakeGitClient:
            def get_repository_path(self, cwd):
                return repository_path

            def is_same_repository(self, cwd, expected):
                return Path(expected) == repository_path

            def get_worktree_path(self, cwd):
                return worktree

            def get_current_branch(self, cwd):
                return branch

            def get_head_commit(self, cwd):
                return "commit-001"

        class FakeGitHubClient:
            def __init__(self, repository):
                pass

            @staticmethod
            def get_repository_info(cwd):
                return {"nameWithOwner": "example/ecommerce", "defaultBranchRef": {"name": "main"}}

            def get_branch_pr(self, branch_name):
                raise RuntimeError("브랜치 PR 조회 실패")

            def find_merged_pr(self, branch_name, commit_hash):
                if (branch_name, commit_hash) != (branch, "commit-001"):
                    raise ValueError("다른 PR입니다.")
                return 42

            def get_pr(self, number):
                return {"number": number, "state": "MERGED", "headRefName": branch, "baseRefName": "v1/feat/product-api", "headRefOid": "commit-001"}

            def is_ci_passed(self, number):
                return True

        with patch.object(reconcile_task, "Database", return_value=self.database), \
             patch("harness.application.register_pr_usecase.GitClient", FakeGitClient), \
             patch("harness.application.register_pr_usecase.GitHubClient", FakeGitHubClient), \
             patch("harness.application.complete_task_usecase.GitClient", FakeGitClient), \
             patch("harness.application.complete_task_usecase.GitHubClient", FakeGitHubClient):
            reconcile_task.main("session-001", "TASK-001", str(worktree), "v1/feat/product-api")
            reconcile_task.main("session-001", "TASK-001", str(worktree), "v1/feat/product-api")

        with self.database.transaction() as connection:
            session = SQLiteSessionRepository(connection).find_by_id("session-001")
            self.assertEqual(session.status, SessionStatus.COMPLETED)
            self.assertEqual(session.tasks[0].branch, branch)
            self.assertEqual(session.tasks[0].pr_number, 42)
            self.assertEqual(session.tasks[0].status, TaskStatus.COMPLETED)

    def test_task_branch_is_fixed_after_first_tool_call(self):
        branch = "v1/feat/task-001-add-product-api"
        repository_path = Path(__file__).resolve().parents[4]

        with self.database.transaction() as connection:
            repository = SQLiteSessionRepository(connection)
            session = repository.find_by_id("session-001")
            session.approve_task("TASK-001", "approved-hash")
            session.change_status_to_implementation()
            repository.save(session)

        class FakeGitClient:
            current_branch = branch

            def is_same_repository(self, cwd, expected):
                return True

            def get_current_branch(self, cwd):
                return self.current_branch

            def get_worktree_path(self, cwd):
                return repository_path / ".worktree" / "TASK-001"

        class FakePlanHash:
            def execute(self, session_id, task_id, output_path):
                return "approved-hash"

        git_client = FakeGitClient()
        usecase = StartTaskUseCase(self.database, git_client, FakePlanHash())
        usecase.execute("session-001", "TASK-001", branch, str(repository_path / ".worktree" / "TASK-001"), repository_path)

        git_client.current_branch = "v1/feat/task-001-other-name"
        with self.assertRaisesRegex(ValueError, "등록된 Task Branch"):
            usecase.execute("session-001", "TASK-001", git_client.current_branch, str(repository_path / ".worktree" / "TASK-001"), repository_path)

        with self.database.transaction() as connection:
            session = SQLiteSessionRepository(connection).find_by_id("session-001")
            self.assertEqual(session.tasks[0].branch, branch)


if __name__ == "__main__":
    unittest.main()
