import re
from pathlib import Path

from application.model.task_plan import TaskPlan
from infrastructure.persistence.sqlite_session_repository import (SQLiteSessionRepository)

class ApproveTaskUseCase:
    def __init__(self, database):
        self._database = database

    def execute(self, session_id, task_id, approved_plan_hash, output_path):
        session_id = self._validate_session_id(session_id)
        task_id = self._validate_task_id(task_id)

        with self._database.transaction() as connection:
            repository = SQLiteSessionRepository(connection)
            session = self._validate_session(repository.find_by_id(session_id))
            plan = self._read_plan(session_id, task_id, output_path)
            self._ensure_plan_unchanged(plan, approved_plan_hash)
            self._ensure_registered_plan_matches(session, plan)
            session.approve_task(task_id, plan.plan_hash)
            repository.save(session)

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

    def _validate_session(self, session):
        if session is None:
            raise ValueError("존재하지 않는 Session입니다.")
        return session

    def _ensure_single_plan(self, paths):
        if len(paths) != 1:
            raise ValueError("Task 구현 계획은 하나만 존재해야 합니다.")

    def _ensure_plan_unchanged(self, plan, approved_plan_hash):
        if plan.plan_hash != approved_plan_hash:
            raise ValueError("사용자가 확인한 작업 계획과 일치하지 않습니다.")

    def _ensure_registered_plan_matches(self, session, plan):
        for task in session.tasks:
            if task.id == plan.task_id:
                if task.title != plan.title:
                    raise ValueError("등록된 Task의 제목이 변경되었습니다.")

                if task.dependencies != frozenset(plan.dependencies):
                    raise ValueError("등록된 Task의 선행 관계가 변경되었습니다.")

                return

        raise ValueError("등록되지 않은 Task입니다.")