from enum import Enum


class TaskStatus(str, Enum):
    PENDING_APPROVAL = "PENDING_APPROVAL"
    APPROVED = "APPROVED"
    IN_PROGRESS = "IN_PROGRESS"
    COMPLETED = "COMPLETED"

class Task:
    def __init__(self, id, session_id, title, status, plan_hash, dependencies, pr_number=None, branch=None):
        self.id = id
        self.session_id = session_id
        self.title = title
        self._status = status
        self._plan_hash = plan_hash
        self._dependencies = self._validate_dependencies(dependencies)
        self._pr_number = pr_number
        self._branch = branch

    @classmethod
    def create(cls, id, session_id, title, dependencies=()):
        return cls(id, session_id, title, TaskStatus.PENDING_APPROVAL, None, dependencies)

    @classmethod
    def load(cls, id, session_id, title, status, plan_hash, dependencies, pr_number=None, branch=None):
        return cls(id, session_id, title, TaskStatus(status), plan_hash, dependencies, pr_number, branch)

    @property
    def status(self):
        return self._status

    @property
    def plan_hash(self):
        return self._plan_hash

    @property
    def dependencies(self):
        return self._dependencies

    @property
    def pr_number(self):
        return self._pr_number

    @property
    def branch(self):
        return self._branch

    def change_status_to_approved(self, plan_hash):
        self._ensure_approvable()
        self._plan_hash = self._validate_plan_hash(plan_hash)
        self._status = TaskStatus.APPROVED

    def change_status_to_in_progress(self, branch):
        self._ensure_executable()
        self._branch = branch
        self._status = TaskStatus.IN_PROGRESS

    def register_branch(self, branch):
        if self._status != TaskStatus.IN_PROGRESS or self._branch is not None:
            raise ValueError("Task Branch를 등록할 수 없습니다.")
        if not branch:
            raise ValueError("Task Branch가 필요합니다.")
        self._branch = branch

    def change_status_to_completed(self):
        self._ensure_completable()
        self._status = TaskStatus.COMPLETED

    def register_pr(self, pr_number):
        if self._status != TaskStatus.IN_PROGRESS:
            raise ValueError("실행 중인 Task에만 PR을 등록할 수 있습니다.")
        if type(pr_number) is not int or pr_number <= 0:
            raise ValueError("올바른 PR 번호가 필요합니다.")
        if self._pr_number is not None and self._pr_number != pr_number:
            raise ValueError("다른 PR이 이미 등록되어 있습니다.")
        self._pr_number = pr_number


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
        if self._status not in (TaskStatus.PENDING_APPROVAL, TaskStatus.APPROVED):
            raise ValueError("계획 중인 Task만 승인할 수 있습니다.")

    def _ensure_executable(self):
        if self._status == TaskStatus.PENDING_APPROVAL:
            raise ValueError("승인된 Task만 실행할 수 있습니다.")

    def _ensure_completable(self):
        if self._status != TaskStatus.IN_PROGRESS:
            raise ValueError("실행 중인 Task만 완료할 수 있습니다.")
