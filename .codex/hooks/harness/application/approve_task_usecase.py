import re
from pathlib import Path

from harness.domain.task_plan import TaskPlan
from harness.persist.sqlite_task_repository import SQLiteTaskRepository

class ApproveTaskUseCase:
    def __init__(self, database):
        self._database = database

    def execute(self, session_id, task_id, output_path):
        session_id = self._validate_session_id(session_id)
        task_id = self._validate_task_id(task_id)

        with self._database.transaction() as connection:
            repository = SQLiteTaskRepository(connection)
            if repository.is_approved(session_id):
                raise ValueError("전체 승인 전 상태에서만 수행할 수 있습니다.")
            plan = self._read_plan(session_id, task_id, output_path)
            task = repository.get_task(session_id, task_id)
            if task is None:
                raise ValueError("존재하지 않는 Task입니다.")
            self._ensure_registered_plan_matches(task, plan)
            task.change_status_to_approved(plan.plan_hash)
            repository.save_task(task)

    def _read_plan(self, session_id, task_id, output_path):
        session_path = Path(output_path) / session_id
        paths = list(session_path.glob(f"{task_id}-*.md"))
        self._ensure_single_plan(paths)
        path = paths[0]
        return TaskPlan.parse(path.name, path.read_bytes())


    # 값 검증===============================================

    def _validate_session_id(self, session_id):
        if not re.fullmatch(r"[a-zA-Z0-9_-]+", session_id):
            raise ValueError("잘못된 Session ID입니다.")
        return session_id

    def _validate_task_id(self, task_id):
        if not re.fullmatch(r"TASK-[0-9]{3}", task_id):
            raise ValueError("잘못된 Task ID입니다.")
        return task_id

    def _ensure_single_plan(self, paths):
        if len(paths) != 1:
            raise ValueError("Task 구현 계획은 하나만 존재해야 합니다.")

    def _ensure_registered_plan_matches(self, task, plan):
        if task.title != plan.title:
            raise ValueError("등록된 Task의 제목이 변경되었습니다.")
        if task.dependencies != frozenset(plan.dependencies):
            raise ValueError("등록된 Task의 선행 관계가 변경되었습니다.")
