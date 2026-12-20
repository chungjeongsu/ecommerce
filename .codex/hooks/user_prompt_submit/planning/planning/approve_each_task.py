import re
from pathlib import Path

from harness.domain.task import Task
from harness.domain.task_plan import TaskPlan
from harness.domain.TaskDependencyPolicy import TaskDependencyPolicy
from harness.persist.sqlite_task_repository import SQLiteTaskRepository


# 설정 =======================================================================
REPOSITORY_PATH = Path(__file__).resolve().parents[5]
OUTPUT_PATH = REPOSITORY_PATH / ".agents" / "output"

SESSION_ID_PATTERN = r"[a-zA-Z0-9_-]+"
TASK_ID_PATTERN = r"TASK-[0-9]{3}"


# 개별 Task 승인 ==============================================================
def handle_approve_each_task(database, session_id, task_id):
    validate_session_id(session_id)
    validate_task_id(task_id)

    with database.transaction() as connection:
        task_repository = SQLiteTaskRepository(connection)
        if task_repository.is_approved(session_id):
            return

        plans = read_plans(session_id)
        register_plans(task_repository, session_id, plans)

        approve_task(task_repository, session_id, task_id, plans)


# 계획 파일 조회 ===============================================================
def read_plans(session_id):
    session_path = OUTPUT_PATH / session_id
    paths = sorted(session_path.glob("*.md"))

    if not paths:
        raise ValueError("등록할 작업 계획이 존재하지 않습니다.")

    plans = {}

    for path in paths:
        plan = TaskPlan.parse(path.name, path.read_bytes())

        if plan.task_id in plans:
            raise ValueError("중복된 Task 구현 계획이 존재합니다.")

        plans[plan.task_id] = plan

    return plans


# 신규 Task 등록 ==============================================================
def register_plans(repository, session_id, plans):
    registered = repository.list_tasks(session_id)
    registered_ids = {task.id for task in registered}

    new_tasks = [
        Task.create(
            id=plan.task_id,
            session_id=session_id,
            title=plan.title,
            dependencies=plan.dependencies,
        )
        for plan in plans.values()
        if plan.task_id not in registered_ids
    ]

    if new_tasks:
        TaskDependencyPolicy().ensure_valid(registered + new_tasks)
        repository.add_tasks(new_tasks)


# Task 승인 ==================================================================
def approve_task(repository, session_id, task_id, plans):
    plan = plans.get(task_id)
    task = repository.get_task(session_id, task_id)

    if plan is None:
        raise ValueError("Task 구현 계획이 존재하지 않습니다.")

    if task is None:
        raise ValueError("존재하지 않는 Task입니다.")

    validate_registered_plan(task, plan)

    task.change_status_to_approved(plan.plan_hash)
    repository.save_task(task)


# 값 검증 =====================================================================
def validate_session_id(session_id):
    if not re.fullmatch(SESSION_ID_PATTERN, session_id):
        raise ValueError("잘못된 Session ID입니다.")


def validate_task_id(task_id):
    if not re.fullmatch(TASK_ID_PATTERN, task_id):
        raise ValueError("잘못된 Task ID입니다.")


def validate_registered_plan(task, plan):
    if task.title != plan.title:
        raise ValueError("등록된 Task의 제목이 변경되었습니다.")

    if task.dependencies != frozenset(plan.dependencies):
        raise ValueError("등록된 Task의 선행 관계가 변경되었습니다.")
