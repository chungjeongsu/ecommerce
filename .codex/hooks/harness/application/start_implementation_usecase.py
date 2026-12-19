import re
from pathlib import Path

from harness.domain.task_plan import TaskPlan
from harness.domain.task import TaskStatus
from harness.persist.sqlite_task_repository import SQLiteTaskRepository

class StartImplementationUseCase:
    def __init__(self, database):
        self._database = database

    def execute(self, session_id, output_path):
        session_id = self._validate_session_id(session_id)
        with self._database.transaction() as connection:
            repository = SQLiteTaskRepository(connection)
            if repository.is_approved(session_id):
                raise ValueError("전체 승인 전 상태에서만 수행할 수 있습니다.")
            tasks = repository.list_tasks(session_id)
            plans = self._read_plans(session_id, output_path)
            self._ensure_task_ids_match(tasks, plans)
            self._ensure_plans_unchanged(tasks, plans)
            if any(task.status != TaskStatus.APPROVED for task in tasks):
                raise ValueError("승인되지 않은 Task가 존재합니다.")
            repository.approve_implementation(session_id)

    def _read_plans(self, session_id, output_path):
        session_path = Path(output_path) / session_id
        plans = {}
        for path in sorted(session_path.glob("*.md")):
            plan = TaskPlan.parse(path.name, path.read_bytes())
            self._ensure_unique_task_plan(plans, plan)
            plans[plan.task_id] = plan
        return plans


    # 값 검증===============================================

    def _validate_session_id(self, session_id):
        if not re.fullmatch(r"[a-zA-Z0-9_-]+", session_id):
            raise ValueError("잘못된 Session ID입니다.")
        return session_id

    def _ensure_unique_task_plan(self, plans, plan):
        if plan.task_id in plans:
            raise ValueError("중복된 Task 구현 계획이 존재합니다.")

    def _ensure_task_ids_match(self, tasks, plans):
        registered_ids = {task.id for task in tasks}
        if not registered_ids:
            raise ValueError("등록된 Task가 존재하지 않습니다.")
        if registered_ids != set(plans):
            raise ValueError("등록된 Task와 현재 작업 계획이 일치하지 않습니다.")

    def _ensure_plans_unchanged(self, tasks, plans):
        for task in tasks:
            if task.plan_hash != plans[task.id].plan_hash:
                raise ValueError(f"{task.id}: 승인되지 않았거나 승인 이후 계획이 변경되었습니다.")
