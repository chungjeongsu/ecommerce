"""
전체 승인된 Task의 상태를 IN_PROGRESS로 변경하고
구현 시작을 위한 Git 세션을 실행한다.
"""

import os
import subprocess
import sys
from pathlib import Path

# 경로 설정 ==================================================================
REPOSITORY_PATH = Path("/mnt/c/ecommerce")
SCRIPT_PATH = Path(__file__).resolve().parent
WORKTREE_PATH = REPOSITORY_PATH / ".worktree"

AGENTS_PATH = REPOSITORY_PATH / ".agents"
OUTPUT_PATH = AGENTS_PATH / "output"
SKILLS_PATH = AGENTS_PATH / "skills" / "github"

CODEX_PATH = REPOSITORY_PATH / ".codex"
HOOKS_PATH = CODEX_PATH / "hooks"

GITHUB_SKILL_PATH = SKILLS_PATH / "SKILL.md"


# Codex 설정 =================================================================
MODEL = "gpt-6.1-terra"
PERMISSIONS = 'default_permissions="git"'
SESSION_TYPE = "git"

CODEX_COMMAND = (
    "codex", "exec",
    "-c", PERMISSIONS,
    "-C", str(REPOSITORY_PATH),
    "--model", MODEL,
)

GIT_BRANCH_COMMAND = (
    "git", "symbolic-ref", "--short", "HEAD",
)


# 환경변수 키 =================================================================
ENV_SESSION_TYPE = "CODEX_SESSION_TYPE"
ENV_PARENT_SESSION_ID = "CODEX_PARENT_SESSION_ID"
ENV_PARENT_BRANCH = "CODEX_PARENT_BRANCH"
ENV_TASK_ID = "CODEX_TASK_ID"

ENV_GIT_AUTHOR_NAME = "GIT_AUTHOR_NAME"
ENV_GIT_AUTHOR_EMAIL = "GIT_AUTHOR_EMAIL"
ENV_GIT_COMMITTER_NAME = "GIT_COMMITTER_NAME"
ENV_GIT_COMMITTER_EMAIL = "GIT_COMMITTER_EMAIL"


# 프롬프트 설정 ===============================================================
PROMPT_TEMPLATE = (
    "당신은 {task_id}의 Git 세션입니다. "
    "계획 브랜치는 {parent_branch}입니다. "
    "{skill_path}를 읽고 Git 세션 절차를 따르세요. "
    "{output_path}/{session_id}에서 해당 Task 계획을 읽으세요. "
    "해당 Task의 구현, 검증, 커밋, 푸시, PR 병합을 마치세요. "
    "병합 후 DB에서 해당 Task가 COMPLETED인지 확인하세요. "
    "IN_PROGRESS로 남았다면 완료 처리 실패 원인을 확인하고 복구를 시도하세요. "
    "완료를 확인하거나 스스로 해결할 수 없는 원인을 보고한 뒤 종료하세요."
)


# 오류 메시지 =================================================================
ERROR_SESSION_NOT_APPROVED = "전체 승인 후에만 수행할 수 있습니다."
ERROR_TASK_NOT_FOUND = "존재하지 않는 Task입니다."
ERROR_PLAN_HASH_MISMATCH = "승인 이후 작업 계획이 변경되었습니다."

USAGE_MESSAGE = "사용법: SESSION_ID TASK_ID"
EXPECTED_ARG_COUNT = 3


# 모듈 탐색 경로 설정 ==========================================================
sys.path.insert(0, str(SCRIPT_PATH))
sys.path.insert(0, str(HOOKS_PATH))

from output_parser import OutputParser
from harness.persist.database import Database
from harness.persist.sqlite_task_repository import SQLiteTaskRepository
from harness.domain.TaskDependencyPolicy import TaskDependencyPolicy


# 메인 로직 ==================================================================
def main(session_id, task_id):
    parent_branch = get_current_branch()

    WORKTREE_PATH.mkdir(parents=True, exist_ok=True)

    update_task_status_in_progress(session_id, task_id, parent_branch)

    return start_git_session(session_id, task_id, parent_branch)

# Task DB 상태 변경 ===========================================================
def update_task_status_in_progress(session_id, task_id, parent_branch):
    database = Database()
    database.initialize()
    plan_hash = OutputParser().get_plan_hash(session_id, task_id, OUTPUT_PATH,)

    with database.transaction() as connection:
        repository = SQLiteTaskRepository(connection)

        task = validate_task(repository, session_id, task_id, plan_hash)
        task_branch = f"{parent_branch}-{task_id.lower()}"
        task.change_status_to_in_progress(task_branch)
        repository.save_task(task)


# Task 실행 가능 여부 검증 =====================================================
def validate_task(repository, session_id, task_id, plan_hash):

    tasks = repository.list_tasks(session_id)

    task = next((task for task in tasks if task.id == task_id), None)

    if task is None:
        raise ValueError(ERROR_TASK_NOT_FOUND)

    if task.plan_hash != plan_hash:
        raise ValueError(ERROR_PLAN_HASH_MISMATCH)

    TaskDependencyPolicy().ensure_executable(task, tasks)

    return task


# Git 세션 실행 ===============================================================
def start_git_session(session_id, task_id, parent_branch):
    author_name, author_email = subprocess.check_output(
        ("git", "log", "-1", "--format=%an%n%ae", parent_branch),
        cwd=REPOSITORY_PATH,
        text=True,
    ).splitlines()

    environment = {
        **os.environ,
        ENV_SESSION_TYPE: SESSION_TYPE,
        ENV_PARENT_SESSION_ID: session_id,
        ENV_PARENT_BRANCH: parent_branch,
        ENV_TASK_ID: task_id,
        ENV_GIT_AUTHOR_NAME: author_name,
        ENV_GIT_AUTHOR_EMAIL: author_email,
        ENV_GIT_COMMITTER_NAME: author_name,
        ENV_GIT_COMMITTER_EMAIL: author_email
    }

    prompt = PROMPT_TEMPLATE.format(
        task_id=task_id,
        parent_branch=parent_branch,
        skill_path=GITHUB_SKILL_PATH,
        output_path=OUTPUT_PATH,
        session_id=session_id,
    )

    return subprocess.run(
        [*CODEX_COMMAND, prompt],
        cwd=REPOSITORY_PATH,
        env=environment,
        check=False,
    ).returncode


# 현재 브랜치 조회 ============================================================
def get_current_branch():
    return subprocess.check_output(
        GIT_BRANCH_COMMAND,
        cwd=REPOSITORY_PATH,
        text=True,
    ).strip()


# 진입점 =====================================================================
if __name__ == "__main__":
    if len(sys.argv) != EXPECTED_ARG_COUNT:
        raise SystemExit(USAGE_MESSAGE)

    raise SystemExit(main(sys.argv[1], sys.argv[2]))