import re
import hashlib
from pathlib import Path

class GetCurrentPlanHashUseCase:
    def execute(self, session_id, task_id, output_path):
        session_id = self._validate_session_id(session_id)
        task_id = self._validate_task_id(task_id)
        session_path = Path(output_path) / session_id
        paths = list(session_path.glob(f"{task_id}-*.md"))
        self._ensure_single_plan(paths)
        return hashlib.sha256(paths[0].read_bytes()).hexdigest()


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