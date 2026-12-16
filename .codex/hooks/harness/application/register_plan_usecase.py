import re
from pathlib import Path

from harness.domain.task_plan import TaskPlan
from harness.domain.task import Task
from harness.persist.sqlite_session_repository import SQLiteSessionRepository

# 생성된 Plan Output 파일의 TASK ID와 DB에 등록된 TASK를 비교해, 추가된 파일이 있을 시 등록한다.
class RegisterPlanUseCase:
    def __init__(self, database):
        self._database = database

    def execute(self, session_id, output_path):
        session_id = self._validate_session_id(session_id)
        plans = self._read_plans(session_id, output_path)
        tasks = self._create_tasks(session_id, plans)

        with self._database.transaction() as connection:
            repository = SQLiteSessionRepository(connection)
            session = self._validate_session(repository.find_by_id(session_id))

            registered_ids = {task.id for task in session.tasks}
            new_tasks = [task for task in tasks if task.id not in registered_ids]

            if new_tasks:
                session.register_tasks(new_tasks)
                repository.save(session)

        return plans

    def _read_plans(self, session_id, output_path):
        session_path = Path(output_path) / session_id
        paths = sorted(session_path.glob("*.md"))
        self._ensure_plans_exist(paths)
        return [TaskPlan.parse(path.name, path.read_bytes()) for path in paths]

    def _create_tasks(self, session_id, plans):
        return [
            Task.create(id=plan.task_id, session_id=session_id, title=plan.title, dependencies=plan.dependencies)
            for plan in plans
        ]


    # 값 검증===============================================
    def _validate_session_id(self, session_id):
        if not re.fullmatch(r"[a-zA-Z0-9_-]+", session_id):
            raise ValueError("잘못된 Session ID입니다.")
        return session_id

    def _validate_session(self, session):
        if session is None:
            raise ValueError("존재하지 않는 Session입니다.")
        return session

    def _ensure_plans_exist(self, paths):
        if not paths:
            raise ValueError("등록할 작업 계획이 존재하지 않습니다.")
