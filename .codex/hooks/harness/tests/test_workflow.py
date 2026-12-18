import hashlib
import io
import json
import os
import sqlite3
import tempfile
import unittest
import sys
from contextlib import closing
from pathlib import Path
from unittest.mock import patch

from harness.application.approve_task_usecase import ApproveTaskUseCase
from harness.application.complete_task_usecase import CompleteTaskUseCase
from harness.domain.session import Session
from harness.domain.task import Task, TaskStatus
from harness.persist.database import Database
from harness.persist.sqlite_session_repository import SQLiteSessionRepository

import post_tool_use

sys.path.insert(0, str(Path(__file__).resolve().parents[4] / ".agents" / "skills" / "github"))
sys.path.insert(0, str(Path(__file__).resolve().parents[4] / ".agents" / "skills" / "separate-plans"))
import start_git_session
import start_implementation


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

    def test_git_session_start_marks_approved_task_running_before_branch_exists(self):
        output_path = self.root / ".agents" / "output"
        plan_dir = output_path / "session-001"
        plan_dir.mkdir(parents=True)
        plan = plan_dir / "TASK-001-add-product-api.md"
        plan.write_text("# 상품 등록 구현 계획\n\n## 작업 정보\n- task_id: TASK-001\n- depends_on: []\n", encoding="utf-8")
        plan_hash = hashlib.sha256(plan.read_bytes()).hexdigest()

        with self.database.transaction() as connection:
            repository = SQLiteSessionRepository(connection)
            session = repository.find_by_id("session-001")
            session.approve_task("TASK-001", plan_hash)
            session.approve_implementation()
            repository.save(session)

        start_git_session.claim_task(self.database, "session-001", "TASK-001", self.root)

        with self.database.transaction() as connection:
            session = SQLiteSessionRepository(connection).find_by_id("session-001")
            self.assertEqual(session.tasks[0].status, TaskStatus.IN_PROGRESS)
            self.assertIsNone(session.tasks[0].branch)

        start_implementation.register_task_branch(
            self.database, "session-001", "TASK-001", "task-001-branch", self.root
        )

        with self.assertRaisesRegex(ValueError, "등록된 Task Branch"):
            start_implementation.register_task_branch(
                self.database, "session-001", "TASK-001", "other-branch", self.root
            )

        with self.database.transaction() as connection:
            session = SQLiteSessionRepository(connection).find_by_id("session-001")
            self.assertEqual(session.tasks[0].branch, "task-001-branch")

        with self.assertRaisesRegex(ValueError, "승인된 Task만 실행"):
            start_git_session.claim_task(self.database, "session-001", "TASK-001", self.root)

    def test_post_tool_use_checks_merge_after_any_git_tool(self):
        branch = "task-001-branch"
        with self.database.transaction() as connection:
            repository = SQLiteSessionRepository(connection)
            session = repository.find_by_id("session-001")
            session.approve_task("TASK-001", "approved-hash")
            session.approve_implementation()
            session.start_task("TASK-001", "approved-hash", branch)
            session.register_pr("TASK-001", 42)
            repository.save(session)

        class FakeGitClient:
            def get_head_commit(self, cwd):
                return "commit-001"

        class FakeGitHubClient:
            def __init__(self, repository):
                pass

            @staticmethod
            def get_repository_info(cwd):
                return {"nameWithOwner": "example/ecommerce"}

            def find_merged_pr_if_any(self, task_branch, commit_hash):
                return 42 if (task_branch, commit_hash) == (branch, "commit-001") else None

        payload = {
            "session_id": "git-001", "cwd": str(self.root), "hook_event_name": "PostToolUse",
            "model": "gpt-6-luna", "permission_mode": "default", "turn_id": "turn-001",
            "tool_use_id": "tool-001", "tool_name": "Read", "tool_input": {}, "tool_response": {},
        }
        environment = {
            "CODEX_SESSION_TYPE": "git", "CODEX_PARENT_SESSION_ID": "session-001",
            "CODEX_PARENT_BRANCH": "plan-branch", "CODEX_TASK_ID": "TASK-001",
        }
        with patch.dict(os.environ, environment), \
             patch.object(sys, "stdin", io.StringIO(json.dumps(payload))), \
             patch.object(post_tool_use, "Database", return_value=self.database), \
             patch.object(post_tool_use, "GitClient", FakeGitClient), \
             patch.object(post_tool_use, "GitHubClient", FakeGitHubClient), \
             patch.object(post_tool_use, "CompleteTaskUseCase") as complete:
            output = post_tool_use.main()

        self.assertIsNone(output.decision)
        complete.return_value.execute.assert_called_once_with(
            "session-001", "TASK-001", str(self.root / ".worktree" / "TASK-001"), "plan-branch", 42
        )

    def test_ready_tasks_follow_dependencies(self):
        with self.database.transaction() as connection:
            repository = SQLiteSessionRepository(connection)
            session = repository.find_by_id("session-001")
            session.register_tasks([Task.create("TASK-002", session.id, "후속", ("TASK-001",))])
            session.approve_task("TASK-001", "hash-001")
            session.approve_task("TASK-002", "hash-002")
            session.approve_implementation()
            repository.save(session)

        self.assertEqual(start_git_session.list_ready_tasks(self.database, "session-001"), ["TASK-001"])

        with self.database.transaction() as connection:
            repository = SQLiteSessionRepository(connection)
            session = repository.find_by_id("session-001")
            session.start_task("TASK-001", "hash-001", "branch-001")
            session.complete_task("TASK-001")
            repository.save(session)

        self.assertEqual(start_git_session.list_ready_tasks(self.database, "session-001"), ["TASK-002"])

    def test_existing_session_status_migrates_to_approval_flag(self):
        legacy_path = self.root / "legacy.sqlite3"
        with closing(sqlite3.connect(legacy_path)) as connection:
            connection.execute("CREATE TABLE session (id TEXT PRIMARY KEY, title TEXT NOT NULL, status TEXT NOT NULL)")
            connection.execute("INSERT INTO session VALUES ('legacy', '기존 계획', 'IMPLEMENTATION')")
            connection.commit()

        database = Database()
        database._path = legacy_path
        database.initialize()

        with database.transaction() as connection:
            repository = SQLiteSessionRepository(connection)
            session = repository.find_by_id("legacy")
            self.assertTrue(session.implementation_approved)
            repository.save(session)

    def test_merged_pr_completes_task_and_registers_pr(self):
        branch = "task-001-branch"
        with self.database.transaction() as connection:
            repository = SQLiteSessionRepository(connection)
            session = repository.find_by_id("session-001")
            session.approve_task("TASK-001", "hash-001")
            session.approve_implementation()
            session.start_task("TASK-001", "hash-001", branch)
            repository.save(session)

        repository_path = Path(__file__).resolve().parents[4]
        worktree = repository_path / ".worktree" / "TASK-001"

        class FakeGitClient:
            def get_repository_path(self, cwd):
                return repository_path

            def is_same_repository(self, cwd, expected):
                return True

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
                return {"nameWithOwner": "example/ecommerce"}

            def get_pr(self, number):
                return {"state": "MERGED", "headRefName": branch, "baseRefName": "plan-branch", "headRefOid": "commit-001"}

            def is_ci_passed(self, number):
                return True

        with patch("harness.application.complete_task_usecase.GitClient", FakeGitClient), \
             patch("harness.application.complete_task_usecase.GitHubClient", FakeGitHubClient):
            CompleteTaskUseCase(self.database).execute("session-001", "TASK-001", str(worktree), "plan-branch", 42)

        with self.database.transaction() as connection:
            session = SQLiteSessionRepository(connection).find_by_id("session-001")
            self.assertEqual(session.tasks[0].pr_number, 42)
            self.assertEqual(session.tasks[0].status, TaskStatus.COMPLETED)
            self.assertTrue(session.is_complete)


if __name__ == "__main__":
    unittest.main()
