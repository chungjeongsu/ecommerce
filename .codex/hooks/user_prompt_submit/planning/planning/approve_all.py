from .approve_each_task import read_plans, register_plans, validate_session_id

from harness.domain.task import TaskStatus
from harness.persist.sqlite_task_repository import SQLiteTaskRepository


# 전체 승인 ===================================================================
def handle_approve_all(database, session_id):
    validate_session_id(session_id)

    with database.transaction() as connection:
        task_repository = SQLiteTaskRepository(connection)
        if task_repository.is_approved(session_id):
            return

        plans = read_plans(session_id)
        register_plans(task_repository, session_id, plans)

        tasks = task_repository.list_tasks(session_id)

        validate_task_ids(tasks, plans)
        validate_task_statuses(tasks)
        validate_plan_hashes(tasks, plans)

        task_repository.approve_implementation(session_id)


# 값 검증 =====================================================================
def validate_task_ids(tasks, plans):
    registered_ids = {task.id for task in tasks}

    if not registered_ids:
        raise ValueError("등록된 Task가 존재하지 않습니다.")

    if registered_ids != set(plans):
        raise ValueError("등록된 Task와 현재 작업 계획이 일치하지 않습니다.")


def validate_task_statuses(tasks):
    if any(task.status != TaskStatus.APPROVED for task in tasks):
        raise ValueError("승인되지 않은 Task가 존재합니다.")


def validate_plan_hashes(tasks, plans):
    for task in tasks:
        if task.plan_hash != plans[task.id].plan_hash:
            raise ValueError(f"{task.id}: 승인되지 않았거나 승인 이후 계획이 변경되었습니다.")
