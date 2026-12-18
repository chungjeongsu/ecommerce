from copy import deepcopy
from harness.domain.task import Task, TaskStatus
from harness.domain.TaskDependencyPolicy import TaskDependencyPolicy

class Session:
    def __init__(self, id, title, implementation_approved, tasks):
        self.id = id
        self.title = title
        self.implementation_approved = bool(implementation_approved)
        self._dependency_service = TaskDependencyPolicy()
        self._tasks = self._validate_tasks(tasks)

    @classmethod
    def create(cls, id, title):
        return cls(id, title, False, [])

    @classmethod
    def load(cls, id, title, implementation_approved, tasks):
        return cls(id, title, implementation_approved, tasks)

    @property
    def is_complete(self):
        return self.implementation_approved and bool(self._tasks) and all(
            task.status == TaskStatus.COMPLETED for task in self._tasks.values()
        )

    @property
    def tasks(self):
        return tuple(deepcopy(list(self._tasks.values())))

    def register_tasks(self, tasks):
        self._ensure_planning()
        tasks = list(tasks)
        self._ensure_pending_approval(tasks)
        self._tasks = self._validate_tasks(list(self._tasks.values()) + tasks)

    def approve_task(self, task_id, plan_hash):
        self._ensure_planning()
        task = self._validate_task(task_id)
        task.change_status_to_approved(plan_hash)

    def start_task(self, task_id, plan_hash, branch):
        self._ensure_implementation()
        task = self._validate_task(task_id)
        self._ensure_plan_unchanged(task, plan_hash)
        self._dependency_service.ensure_executable(task, list(self._tasks.values()))
        task.change_status_to_in_progress(branch)

    def ensure_task_running(self, task_id, plan_hash, branch):
        self._ensure_implementation()
        task = self._validate_task(task_id)
        self._ensure_plan_unchanged(task, plan_hash)
        if task.status != TaskStatus.IN_PROGRESS:
            raise ValueError("실행 중인 Task가 아닙니다.")
        if task.branch is None:
            task.register_branch(branch)
        elif task.branch != branch:
            raise ValueError("등록된 Task Branch가 아닙니다.")

    def complete_task(self, task_id):
        self._ensure_implementation()
        task = self._validate_task(task_id)
        task.change_status_to_completed()

    def register_pr(self, task_id, pr_number):
        self._ensure_implementation()
        task = self._validate_task(task_id)
        if any(other.id != task_id and other.pr_number == pr_number for other in self._tasks.values()):
            raise ValueError("다른 Task에 등록된 PR입니다.")
        task.register_pr(pr_number)

    def approve_implementation(self):
        self._ensure_implementable()
        self.implementation_approved = True


    # 불변식===============================================
    def _validate_tasks(self, tasks):
        task_map = {}
        for task in tasks:
            if task.session_id != self.id:
                raise ValueError("다른 Session의 Task입니다.")
            if task.id in task_map:
                raise ValueError("중복된 Task ID가 존재합니다.")
            task_map[task.id] = deepcopy(task)

        self._dependency_service.ensure_valid(list(task_map.values()))
        return task_map

    def _validate_task(self, task_id):
        task = self._tasks.get(task_id)
        if task is None:
            raise ValueError("존재하지 않는 Task입니다.")
        return task

    def _ensure_planning(self):
        if self.implementation_approved:
            raise ValueError("전체 승인 전 상태에서만 수행할 수 있습니다.")

    def _ensure_implementation(self):
        if not self.implementation_approved:
            raise ValueError("전체 승인 후에만 수행할 수 있습니다.")

    def _ensure_pending_approval(self, tasks):
        for task in tasks:
            if task.status != TaskStatus.PENDING_APPROVAL:
                raise ValueError("승인 대기 상태의 Task만 등록할 수 있습니다.")

    def _ensure_implementable(self):
        self._ensure_planning()

        if not self._tasks:
            raise ValueError("등록된 Task가 존재하지 않습니다.")

        for task in self._tasks.values():
            if task.status != TaskStatus.APPROVED:
                raise ValueError("승인되지 않은 Task가 존재합니다.")

    def _ensure_plan_unchanged(self, task, plan_hash):
        if task.plan_hash != plan_hash:
            raise ValueError("승인 이후 작업 계획이 변경되었습니다.")
