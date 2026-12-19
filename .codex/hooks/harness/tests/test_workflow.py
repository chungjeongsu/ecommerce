import hashlib
import io
import json
import os
import sqlite3
import sys
import tempfile
import unittest
from contextlib import closing
from pathlib import Path
from unittest.mock import patch

from harness.application.approve_task_usecase import ApproveTaskUseCase
from harness.application.complete_task_usecase import CompleteTaskUseCase
from harness.application.register_plan_usecase import RegisterPlanUseCase
from harness.application.start_implementation_usecase import StartImplementationUseCase
from harness.domain.task import Task, TaskStatus
from harness.persist.database import Database
from harness.persist.sqlite_task_repository import SQLiteTaskRepository

import post_tool_use
import user_prompt_submit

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
            SQLiteTaskRepository(connection).add_tasks([Task.create("TASK-001", "session-001", "상품 등록")])

    def _task(self, task_id="TASK-001"):
        with self.database.transaction() as connection:
            return SQLiteTaskRepository(connection).get_task("session-001", task_id)

    def _approve_all(self, plan_hash="hash-001"):
        with self.database.transaction() as connection:
            repository = SQLiteTaskRepository(connection)
            for task in repository.list_tasks("session-001"):
                task.change_status_to_approved(plan_hash)
                repository.save_task(task)
            repository.approve_implementation("session-001")

    def test_plan_registration_needs_no_session_row(self):
        output_path = self.root / "output"
        plan_dir = output_path / "new-session"
        plan_dir.mkdir(parents=True)
        (plan_dir / "TASK-001-add-product-api.md").write_text(
            "# 상품 등록 구현 계획\n\n## 작업 정보\n- task_id: TASK-001\n- depends_on: []\n",
            encoding="utf-8",
        )

        RegisterPlanUseCase(self.database).execute("new-session", output_path)

        with self.database.transaction() as connection:
            repository = SQLiteTaskRepository(connection)
            self.assertEqual(repository.get_task("new-session", "TASK-001").status, TaskStatus.PENDING_APPROVAL)
            self.assertIsNone(connection.execute(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'session'"
            ).fetchone())

    def test_first_approval_registers_task_without_session_start(self):
        output_path = self.root / ".agents" / "output"
        plan_dir = output_path / "test-session-without-start"
        plan_dir.mkdir(parents=True, exist_ok=True)
        plan = plan_dir / "TASK-001-add-product-api.md"
        plan.write_text(
            "# 상품 등록 구현 계획\n\n## 작업 정보\n- task_id: TASK-001\n- depends_on: []\n",
            encoding="utf-8",
        )
        payload = {
            "session_id": plan_dir.name, "cwd": str(self.root),
            "hook_event_name": "UserPromptSubmit", "model": "gpt-6-luna",
            "permission_mode": "default", "turn_id": "turn-001",
            "prompt": "[TASK-001 승인]",
        }
        with patch.object(user_prompt_submit, "Database", return_value=self.database), \
             patch.object(user_prompt_submit, "__file__", str(self.root / ".codex" / "hooks" / "user_prompt_submit.py")), \
             patch.object(sys, "stdin", io.StringIO(json.dumps(payload))):
            result = user_prompt_submit.main()

        self.assertIsNone(result.decision)
        with self.database.transaction() as connection:
            task = SQLiteTaskRepository(connection).get_task(plan_dir.name, "TASK-001")
            self.assertEqual(task.status, TaskStatus.APPROVED)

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

        task = self._task()
        self.assertEqual(task.status, TaskStatus.APPROVED)
        self.assertEqual(task.plan_hash, hashlib.sha256(plan.read_bytes()).hexdigest())

    def test_overall_approval_requires_every_task(self):
        output_path = self.root / "output"
        plan_dir = output_path / "session-001"
        plan_dir.mkdir(parents=True)
        (plan_dir / "TASK-001-add-product-api.md").write_text(
            "# 상품 등록 구현 계획\n\n## 작업 정보\n- task_id: TASK-001\n- depends_on: []\n",
            encoding="utf-8",
        )
        with self.assertRaisesRegex(ValueError, "승인되지 않았거나"):
            StartImplementationUseCase(self.database).execute("session-001", output_path)
        self.assertFalse(self._is_approved())

    def _is_approved(self):
        with self.database.transaction() as connection:
            return SQLiteTaskRepository(connection).is_approved("session-001")

    def test_git_session_start_marks_approved_task_running_before_branch_exists(self):
        output_path = self.root / ".agents" / "output"
        plan_dir = output_path / "session-001"
        plan_dir.mkdir(parents=True)
        plan = plan_dir / "TASK-001-add-product-api.md"
        plan.write_text("# 상품 등록 구현 계획\n\n## 작업 정보\n- task_id: TASK-001\n- depends_on: []\n", encoding="utf-8")
        self._approve_all(hashlib.sha256(plan.read_bytes()).hexdigest())

        start_git_session.claim_task(self.database, "session-001", "TASK-001", self.root)
        self.assertEqual(self._task().status, TaskStatus.IN_PROGRESS)
        self.assertIsNone(self._task().branch)

        start_implementation.register_task_branch(
            self.database, "session-001", "TASK-001", "task-001-branch", self.root
        )
        with self.assertRaisesRegex(ValueError, "등록된 Task Branch"):
            start_implementation.register_task_branch(
                self.database, "session-001", "TASK-001", "other-branch", self.root
            )
        self.assertEqual(self._task().branch, "task-001-branch")
        with self.assertRaisesRegex(ValueError, "승인된 Task만 실행"):
            start_git_session.claim_task(self.database, "session-001", "TASK-001", self.root)

    def test_post_tool_use_checks_merge_after_any_git_tool(self):
        branch = "task-001-branch"
        self._approve_all("approved-hash")
        with self.database.transaction() as connection:
            repository = SQLiteTaskRepository(connection)
            task = repository.get_task("session-001", "TASK-001")
            task.change_status_to_in_progress(branch)
            task.register_pr(42)
            repository.save_task(task)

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
            SQLiteTaskRepository(connection).add_tasks([
                Task.create("TASK-002", "session-001", "후속", ("TASK-001",))
            ])
        self._approve_all()
        self.assertEqual(start_git_session.list_ready_tasks(self.database, "session-001"), ["TASK-001"])

        with self.database.transaction() as connection:
            repository = SQLiteTaskRepository(connection)
            task = repository.get_task("session-001", "TASK-001")
            task.change_status_to_in_progress("branch-001")
            task.change_status_to_completed()
            repository.save_task(task)
        self.assertEqual(start_git_session.list_ready_tasks(self.database, "session-001"), ["TASK-002"])

    def test_existing_session_table_migrates_to_task_approval(self):
        legacy_path = self.root / "legacy.sqlite3"
        with closing(sqlite3.connect(legacy_path)) as connection:
            connection.execute("CREATE TABLE session (id TEXT PRIMARY KEY, title TEXT NOT NULL, implementation_approved INTEGER NOT NULL)")
            connection.execute("CREATE TABLE task (id TEXT, session_id TEXT, title TEXT, status TEXT, plan_hash TEXT, pr_number INTEGER, branch TEXT, PRIMARY KEY (session_id, id), FOREIGN KEY (session_id) REFERENCES session(id))")
            connection.execute("CREATE TABLE task_dependency (session_id TEXT, task_id TEXT, depends_on_id TEXT)")
            connection.execute("INSERT INTO session VALUES ('legacy', '기존 계획', 1)")
            connection.execute("INSERT INTO task VALUES ('TASK-001', 'legacy', '상품 등록', 'APPROVED', 'hash', NULL, NULL)")
            connection.execute("INSERT INTO task VALUES ('TASK-002', 'legacy', '후속', 'APPROVED', 'hash-2', NULL, NULL)")
            connection.execute("INSERT INTO task_dependency VALUES ('legacy', 'TASK-002', 'TASK-001')")
            connection.commit()

        database = Database()
        database._path = legacy_path
        database.initialize()
        database.initialize()
        with database.transaction() as connection:
            repository = SQLiteTaskRepository(connection)
            self.assertTrue(repository.is_approved("legacy"))
            self.assertEqual(repository.get_task("legacy", "TASK-001").plan_hash, "hash")
            self.assertEqual(repository.get_task("legacy", "TASK-002").dependencies, frozenset({"TASK-001"}))
            self.assertIsNone(connection.execute(
                "SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'session'"
            ).fetchone())

    def test_merged_pr_completes_task_and_registers_pr(self):
        branch = "task-001-branch"
        self._approve_all()
        with self.database.transaction() as connection:
            repository = SQLiteTaskRepository(connection)
            task = repository.get_task("session-001", "TASK-001")
            task.change_status_to_in_progress(branch)
            repository.save_task(task)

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

        self.assertEqual(self._task().pr_number, 42)
        self.assertEqual(self._task().status, TaskStatus.COMPLETED)


if __name__ == "__main__":
    unittest.main()
