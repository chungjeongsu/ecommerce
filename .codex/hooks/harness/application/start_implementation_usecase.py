import re
from pathlib import Path

from application.model.task_plan import TaskPlan
from infrastructure.persistence.sqlite_session_repository import (SQLiteSessionRepository)

class StartImplementationUseCase:
    def __init__(self, database):
        self._database = database

    def execute(self, session_id, output_path):
        session_id = self._validate_session_id(session_id)
        with self._database.transaction() as connection:
            repository = SQLiteSessionRepository(connection)
            session = self._validate_session(repository.find_by_id(session_id))
            plans = self._read_plans(session_id, output_path)
            self._ensure_task_ids_match(session, plans)
            self._ensure_plans_unchanged(session, plans)
            session.change_status_to_implementation()
            repository.save(session)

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

    def _validate_session(self, session):
        if session is None:
            raise ValueError("존재하지 않는 Session입니다.")
        return session

    def _ensure_unique_task_plan(self, plans, plan):
        if plan.task_id in plans:
            raise ValueError("중복된 Task 구현 계획이 존재합니다.")

    def _ensure_task_ids_match(self, session, plans):
        registered_ids = {task.id for task in session.tasks}
        if registered_ids != set(plans):
            raise ValueError("등록된 Task와 현재 작업 계획이 일치하지 않습니다.")

    def _ensure_plans_unchanged(self, session, plans):
        for task in session.tasks:
            if task.plan_hash != plans[task.id].plan_hash:
                raise ValueError(f"{task.id}: 승인되지 않았거나 승인 이후 계획이 변경되었습니다.")