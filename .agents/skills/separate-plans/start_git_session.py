"""승인된 Task의 Git 세션을 시작한다."""

import os
import subprocess
import sys
from pathlib import Path

# 설정 =======================================================================
REPOSITORY_PATH = Path("/mnt/c/ecommerce")
OUTPUT_PATH = REPOSITORY_PATH / ".agents" / "output"

MODEL = "gpt-6-luna"
PERMISSIONS = 'default_permissions="git"'

sys.path.insert(0, str(Path(__file__).resolve().parent))
sys.path.insert(0, str(REPOSITORY_PATH / ".codex" / "hooks"))
from output_parser import OutputParser
from harness.persist.database import Database
from harness.persist.sqlite_task_repository import SQLiteTaskRepository
from harness.domain.TaskDependencyPolicy import TaskDependencyPolicy


# 메인 로직 ==================================================================
# 1. 현재 브랜치 확인
# 2. 현재 실행하려는 TASK DB 상태 진행중으로 변경
def main(session_id, task_id):
    parent_branch = get_current_branch()

    update_task_status_in_progress(session_id, task_id)

    return start_git_session(session_id, task_id, parent_branch)


# Task DB 상태 변경 =============================================================
def update_task_status_in_progress(session_id, task_id):
    database = Database()
    database.initialize()

    plan_hash = OutputParser().get_plan_hash(
        session_id, task_id, OUTPUT_PATH
    )

    with database.transaction() as connection:
        repository = SQLiteTaskRepository(connection)
        task = validate_task(repository, session_id, task_id, plan_hash)

        task.change_status_to_in_progress(None)
        repository.save_task(task)


# Task 실행 가능 여부 검증 ====================================================
def validate_task(repository, session_id, task_id, plan_hash):
    if not repository.is_approved(session_id):
        raise ValueError("전체 승인 후에만 수행할 수 있습니다.")

    tasks = repository.list_tasks(session_id)
    task = next((task for task in tasks if task.id == task_id), None)

    if task is None:
        raise ValueError("존재하지 않는 Task입니다.")

    if task.plan_hash != plan_hash:
        raise ValueError("승인 이후 작업 계획이 변경되었습니다.")

    TaskDependencyPolicy().ensure_executable(task, tasks)

    return task


# Git 세션 실행 ==============================================================
def start_git_session(session_id, task_id, parent_branch):
    environment = {
        **os.environ,
        "CODEX_SESSION_TYPE": "git",
        "CODEX_PARENT_SESSION_ID": session_id,
        "CODEX_PARENT_BRANCH": parent_branch,
        "CODEX_TASK_ID": task_id,
    }

    prompt = (
        f"당신은 {task_id}의 Git 세션입니다. "
        f"계획 브랜치는 {parent_branch}입니다. "
        ".agents/skills/github/SKILL.md를 읽고 Git 세션 절차를 따르세요. "
        f".agents/output/{session_id}에서 해당 Task 계획을 읽으세요."
    )

    return subprocess.run(
        [
            "codex", "exec",
            "-c", PERMISSIONS,
            "-C", str(REPOSITORY_PATH),
            "--model", MODEL,
            prompt,
        ],
        cwd=REPOSITORY_PATH,
        env=environment,
        check=False,
    ).returncode


# 현재 브랜치 조회 ============================================================
def get_current_branch():
    return subprocess.check_output(
        ["git", "symbolic-ref", "--short", "HEAD"],
        cwd=REPOSITORY_PATH,
        text=True,
    ).strip()


# 진입점 =====================================================================
if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit("사용법: SESSION_ID TASK_ID")

    raise SystemExit(main(sys.argv[1], sys.argv[2]))