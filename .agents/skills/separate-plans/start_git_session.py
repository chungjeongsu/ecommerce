"""실행 가능한 Task를 조회하거나 승인된 Task의 Git 세션을 시작한다."""

import json
import os
import subprocess
import sys
from pathlib import Path

REPOSITORY_PATH = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(Path(__file__).resolve().parent))
sys.path.insert(0, str(REPOSITORY_PATH / ".agents" / "skills" / "github"))
sys.path.insert(0, str(REPOSITORY_PATH / ".codex" / "hooks"))

from output_parser import OutputParser
from repository import GitClient
from harness.persist.database import Database
from harness.persist.sqlite_task_repository import SQLiteTaskRepository
from harness.domain.task import TaskStatus
from harness.domain.TaskDependencyPolicy import TaskDependencyPolicy


def main(session_id, task_id=None):
    database = Database()
    database.initialize()

    if task_id is None:
        print(json.dumps(list_ready_tasks(database, session_id)))
        return 0

    parent_branch = GitClient().get_current_branch(REPOSITORY_PATH)
    claim_task(database, session_id, task_id, REPOSITORY_PATH)
    return _start_git_session(session_id, task_id, parent_branch)


def list_ready_tasks(database, session_id):
    with database.transaction() as connection:
        repository = SQLiteTaskRepository(connection)
        if not repository.is_approved(session_id):
            raise ValueError("전체 승인된 계획이 아닙니다.")
        tasks = repository.list_tasks(session_id)
        completed = {task.id for task in tasks if task.status == TaskStatus.COMPLETED}
        return sorted(
            task.id for task in tasks
            if task.status == TaskStatus.APPROVED and task.dependencies <= completed
        )


def claim_task(database, session_id, task_id, repository_path):
    output_path = Path(repository_path) / ".agents" / "output"
    plan_hash = OutputParser().get_plan_hash(session_id, task_id, output_path)
    with database.transaction() as connection:
        repository = SQLiteTaskRepository(connection)
        if not repository.is_approved(session_id):
            raise ValueError("전체 승인 후에만 수행할 수 있습니다.")
        tasks = repository.list_tasks(session_id)
        task = next((task for task in tasks if task.id == task_id), None)
        if task is None:
            raise ValueError("존재하지 않는 Task입니다.")
        if task.plan_hash != plan_hash:
            raise ValueError("승인 이후 작업 계획이 변경되었습니다.")
        TaskDependencyPolicy().ensure_executable(task, tasks)
        task.change_status_to_in_progress(None)
        repository.save_task(task)


def _start_git_session(session_id, task_id, parent_branch):
    environment = os.environ.copy()
    environment.update({
        "CODEX_SESSION_TYPE": "git",
        "CODEX_PARENT_SESSION_ID": session_id,
        "CODEX_PARENT_BRANCH": parent_branch,
        "CODEX_TASK_ID": task_id,
    })
    prompt = (
        f"당신은 {task_id}의 Git 세션입니다. 계획 브랜치는 {parent_branch}입니다. "
        ".agents/skills/github/SKILL.md를 읽고 Git 세션 절차를 따르세요. "
        f".agents/output/{session_id}에서 해당 Task 계획을 읽으세요."
    )
    return subprocess.run(
        ["codex", "exec", "-c", 'default_permissions="git"', "-C", str(REPOSITORY_PATH),
         "--model", "gpt-6-luna", prompt],
        cwd=REPOSITORY_PATH,
        env=environment,
        check=False,
    ).returncode


if __name__ == "__main__":
    if len(sys.argv) not in (2, 3):
        raise SystemExit("사용법: python3 -I .agents/skills/separate-plans/start_git_session.py SESSION_ID [TASK_ID]")
    raise SystemExit(main(*sys.argv[1:]))
