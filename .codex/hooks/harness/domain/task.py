from enum import Enum


class TaskStatus(str, Enum):
    PENDING_APPROVAL = "PENDING_APPROVAL"
    APPROVED = "APPROVED"
    IN_PROGRESS = "IN_PROGRESS"
    COMPLETED = "COMPLETED"
    FAILED = "FAILED"

class Task:
    def __init__(self, id, session_id, title, status, plan_hash, dependencies):
        self.id = id
        self.session_id = session_id
        self.title = title
        self._status = status
        self._plan_hash = plan_hash
        self._dependencies = self._validate_dependencies(dependencies)

    @classmethod
    def create(cls, id, session_id, title, dependencies=()):
        return cls(id, session_id, title, TaskStatus.PENDING_APPROVAL, None, dependencies)

    @classmethod
    def load(cls, id, session_id, title, status, plan_hash, dependencies):
        return cls(id, session_id, title, TaskStatus(status), plan_hash, dependencies)

    @property
    def status(self):
        return self._status

    @property
    def plan_hash(self):
        return self._plan_hash

    @property
    def dependencies(self):
        return self._dependencies

    def change_status_to_approved(self, plan_hash):
        self._ensure_approvable()
        self._plan_hash = self._validate_plan_hash(plan_hash)
        self._status = TaskStatus.APPROVED

    def change_status_to_in_progress(self):
        self._ensure_executable()
        self._status = TaskStatus.IN_PROGRESS

    def change_status_to_completed(self):
        self._ensure_completable()
        self._status = TaskStatus.COMPLETED


    # 불변식===============================================
    def _validate_plan_hash(self, plan_hash):
        if not plan_hash:
            raise ValueError("Plan Hash가 필요합니다.")

        return plan_hash

    def _validate_dependencies(self, dependencies):
        dependencies = tuple(dependencies)

        if self.id in dependencies:
            raise ValueError("자기 자신을 참조할 수 없습니다.")

        if len(dependencies) != len(set(dependencies)):
            raise ValueError("중복된 선행 Task가 존재합니다.")

        return frozenset(dependencies)

    def _ensure_approvable(self):
        if self._status != TaskStatus.PENDING_APPROVAL:
            raise ValueError("승인 대기 상태에서만 승인할 수 있습니다.")

    def _ensure_executable(self):
        if self._status != TaskStatus.APPROVED:
            raise ValueError("승인된 Task만 실행할 수 있습니다.")

    def _ensure_completable(self):
        if self._status != TaskStatus.IN_PROGRESS:
            raise ValueError("실행 중인 Task만 완료할 수 있습니다.")