import json
import os
import subprocess
import sys
from pathlib import Path


# 설정 =======================================================================
SCRIPT_PATH = Path(__file__).resolve().parent
REPOSITORY_PATH = SCRIPT_PATH.parents[2]
HOOKS_PATH = REPOSITORY_PATH / ".codex/hooks"
OUTPUT_PATH = REPOSITORY_PATH / ".agents/output"
SKILLS_PATH = REPOSITORY_PATH / ".agents/skills"
ORCHESTRATION_SKILL_PATH = SKILLS_PATH / "orchestration/SKILL.md"

MODEL = "gpt-6.1-terra"
PERMISSIONS = 'default_permissions="orchestration"'
SESSION_TYPE = "orchestration"

CODEX_COMMAND = (
    "codex", "exec",
    "--trust",
    "-c", PERMISSIONS,
    "--model", MODEL,
    "-c", 'model_reasoning_effort="medium"',
)


# 모듈 import ================================================================
sys.path.insert(0, str(HOOKS_PATH))

from harness.persist.database import Database
from harness.persist.sqlite_task_repository import SQLiteTaskRepository
from harness.domain.task import TaskStatus


# 메인 로직 ==================================================================
def main(session_id):
    validate_approval(session_id)

    tasks = get_tasks(session_id)

    result = start_orchestration_session(session_id, tasks)

    tasks = get_tasks(session_id)

    completed = bool(tasks) and all(task.status == TaskStatus.COMPLETED for task in tasks)

    success = result.returncode == 0 and completed
    exit_code = 0 if success else 1

    print(json.dumps({
        "success": success,
        "session_id": session_id,
        "completed": completed,
        "tasks": serialize_tasks(tasks),
        "exit_code": exit_code,
        "agent_output": result.stdout.strip(),
        "error_output": result.stderr.strip(),
    }, ensure_ascii=False))

    return exit_code


# SESSION 검증 및 TASK 조회 ===================================================
def get_tasks(session_id):
    database = Database()
    with database.transaction() as connection:
        repository = SQLiteTaskRepository(connection)
        if not repository.is_approved(session_id):
            raise ValueError("전체 승인 후에만 실행할 수 있습니다.")

        return repository.list_tasks(session_id)


# TASK 정보 변환 ==============================================================
def serialize_tasks(tasks):
    return [
        {
            "task_id": task.id,
            "title": task.title,
            "status": task.status.value,
            "depends_on": sorted(task.dependencies),
            "branch": task.branch,
            "pr_number": task.pr_number,
        }
        for task in tasks
    ]

# [전체 승인] 검증 =============================================================
def validate_approval(session_id):
    database = Database()
    with database.transaction() as connection:
        repository = SQLiteTaskRepository(connection)
        if not repository.is_approved(session_id):
            raise ValueError("전체 승인 후에만 실행할 수 있습니다.")


# Orchestration 세션 실행 =====================================================
def start_orchestration_session(session_id, tasks):
    environment = {
        **os.environ,
        "CODEX_SESSION_TYPE": SESSION_TYPE,
    }

    task_info = json.dumps(
        serialize_tasks(tasks),
        ensure_ascii=False,
        indent=2,
    )

    prompt = (
        f"{ORCHESTRATION_SKILL_PATH}의 규칙을 준수하세요.\n"
        f"SESSION ID: {session_id}\n"
        f"계획 경로: {OUTPUT_PATH / session_id}\n"
        f"현재 TASK 정보:\n{task_info}\n"
        "TASK의 의존 관계와 현재 상태를 분석하세요.\n"
        "필요한 실행기와 Agent를 호출하여 작업을 수행하세요.\n"
        "각 실행 결과를 확인하고 다음 행동을 결정하세요.\n"
        "코드 및 DB 상태를 직접 수정하지 마세요.\n"
        "모든 TASK를 완료하거나 해결할 수 없는 실패를 보고하세요."
    )

    return subprocess.run(
        [
            *CODEX_COMMAND,
            "-C", str(REPOSITORY_PATH),
            prompt,
        ],
        cwd=REPOSITORY_PATH,
        env=environment,
        capture_output=True,
        text=True,
        check=False,
    )


# 진입점 =====================================================================
if __name__ == "__main__":
    try:
        sys.exit(main(*sys.argv[1:]))

    except Exception as e:
        print(json.dumps({
            "success": False,
            "exit_code": 1,
            "error_type": type(e).__name__,
            "error_output": str(e),
        }, ensure_ascii=False))

        sys.exit(1)