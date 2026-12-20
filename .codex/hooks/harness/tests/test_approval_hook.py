import os
import sys
import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import patch


sys.path.insert(0, str(Path(__file__).resolve().parents[2]))

from harness.domain.task import TaskStatus
from harness.persist.database import Database
from harness.persist.sqlite_task_repository import SQLiteTaskRepository
from user_prompt_submit.handler import handle_user_prompt_submit
from user_prompt_submit.planning.planning import approve_each_task


class ApprovalHookTest(unittest.TestCase):
    def setUp(self):
        self.temporary_directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.temporary_directory.cleanup)
        root = Path(self.temporary_directory.name)
        self.database_path = root / "state.sqlite3"
        self.output_path = root / "output"
        self.session_id = "plan-123"
        (self.output_path / self.session_id).mkdir(parents=True)

        database_patch = patch.object(
            Database,
            "__init__",
            lambda database: setattr(database, "_path", self.database_path),
        )
        output_patch = patch.object(approve_each_task, "OUTPUT_PATH", self.output_path)
        session_patch = patch.dict("os.environ", {"CODEX_SESSION_TYPE": "planning"})
        for active_patch in (database_patch, output_patch, session_patch):
            active_patch.start()
            self.addCleanup(active_patch.stop)

    def write_plan(self, task_id, name, dependencies="[]"):
        path = self.output_path / self.session_id / f"{task_id}-{name}.md"
        path.write_text(
            f"# {name} 구현 계획\n\n## 작업 정보\n- task_id: {task_id}\n"
            f"- depends_on: {dependencies}\n\n## 목적\n검증\n",
            encoding="utf-8",
        )
        return path

    def submit(self, prompt):
        handle_user_prompt_submit(SimpleNamespace(session_id=self.session_id, prompt=prompt))

    def tasks(self):
        database = Database()
        with database.transaction() as connection:
            repository = SQLiteTaskRepository(connection)
            return repository.list_tasks(self.session_id), repository.is_approved(self.session_id)

    def test_individual_and_full_approval_are_stored_on_tasks(self):
        self.write_plan("TASK-001", "first")
        self.write_plan("TASK-002", "second", "[TASK-001]")

        self.submit("[TASK-001 승인]")
        with self.assertRaisesRegex(ValueError, "승인되지 않은 Task"):
            self.submit("[전체 승인]")

        self.submit("[TASK-002 승인]")
        self.submit("[전체 승인]")

        tasks, implementation_approved = self.tasks()
        self.assertEqual([task.status for task in tasks], [TaskStatus.APPROVED] * 2)
        self.assertTrue(all(task.plan_hash for task in tasks))
        self.assertTrue(implementation_approved)

    def test_changed_plan_requires_approval_again(self):
        plan = self.write_plan("TASK-001", "first")
        self.submit("[TASK-001 승인]")
        plan.write_text(plan.read_text(encoding="utf-8") + "추가 변경\n", encoding="utf-8")

        with self.assertRaisesRegex(ValueError, "승인 이후 계획이 변경"):
            self.submit("[전체 승인]")
        self.assertFalse(self.tasks()[1])

        self.submit("[TASK-001 승인]")
        self.submit("[전체 승인]")
        self.assertTrue(self.tasks()[1])

    def test_non_approval_prompt_does_not_initialize_database(self):
        self.submit("계획을 확인해줘")
        self.assertFalse(self.database_path.exists())

    def test_default_session_can_approve_task(self):
        self.write_plan("TASK-001", "first")

        with patch.dict("os.environ"):
            os.environ.pop("CODEX_SESSION_TYPE", None)
            self.submit("[TASK-001 승인]")

        self.assertEqual(self.tasks()[0][0].status, TaskStatus.APPROVED)


if __name__ == "__main__":
    unittest.main()
