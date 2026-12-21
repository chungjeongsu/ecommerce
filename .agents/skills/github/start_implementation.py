"""
Git 세션이 준비한 Task worktree를 검증하고
해당 worktree에서 구현 세션을 실행한다.
"""

import os
import subprocess
import sys
from pathlib import Path


# 경로 설정 ==================================================================
SCRIPT_PATH = Path(__file__).resolve().parent
REPOSITORY_PATH = SCRIPT_PATH.parents[2]

AGENTS_PATH = REPOSITORY_PATH / ".agents"
OUTPUT_PATH = AGENTS_PATH / "output"
SKILLS_PATH = AGENTS_PATH / "skills"

CODEX_PATH = REPOSITORY_PATH / ".codex"
HOOKS_PATH = CODEX_PATH / "hooks"

WORKTREE_PATH = REPOSITORY_PATH / ".worktree"
SEPARATE_PLANS_PATH = SKILLS_PATH / "separate-plans"

IMPLEMENTATION_SKILL_PATH = SKILLS_PATH / "implementation" / "SKILL.md"


# Codex 설정 =================================================================
MODEL = "gpt-6-luna"
PERMISSIONS = 'default_permissions="implementation"'
SESSION_TYPE = "implementation"

CODEX_COMMAND = (
    "codex", "exec",
    "--trust",
    "-c", PERMISSIONS,
    "--model", MODEL,
)


# 환경변수 키 =================================================================
ENV_SESSION_TYPE = "CODEX_SESSION_TYPE"
ENV_PARENT_SESSION_ID = "CODEX_PARENT_SESSION_ID"
ENV_PARENT_BRANCH = "CODEX_PARENT_BRANCH"
ENV_TASK_ID = "CODEX_TASK_ID"
ENV_TASK_BRANCH = "CODEX_TASK_BRANCH"


# 프롬프트 설정 ===============================================================
PROMPT_TEMPLATE = (
    "{skill_path}를 읽고 {task_id}만 구현하세요. "
    "{output_path}/{session_id}에서 해당 Task 계획을 읽으세요. "
    "코드 수정·테스트·빌드 결과를 Git 세션에 반환하세요. "
    "구현 세션을 시작한 뒤 시작 사실만 보고하고 종료하지 마세요."
    "구현 세션 프로세스가 끝날 때까지 기다리세요. "
    "완료되면 변경과 검증 결과를 확인하고, 커밋·푸시·PR 생성·필수 CI 대기·병합까지 수행하세요. "
)


# 모듈 탐색 경로 설정 ==========================================================
sys.path.insert(0, str(SCRIPT_PATH))
sys.path.insert(0, str(SEPARATE_PLANS_PATH))
sys.path.insert(0, str(HOOKS_PATH))

from output_parser import OutputParser
from repository import GitClient
from harness.persist.database import Database
from harness.persist.sqlite_task_repository import SQLiteTaskRepository
from harness.domain.task import TaskStatus


# 메인 로직 ===================================================================
def main():
    print("HOME:", os.environ.get("HOME"), flush=True)
    print("CODEX_HOME:", os.environ.get("CODEX_HOME"), flush=True)
    print("CWD:", Path.cwd(), flush=True)

    probe = REPOSITORY_PATH / ".sandbox-probe"

    try:
        probe.touch(exist_ok=False)
        probe.unlink()
        print("ROOT WRITE: SUCCESS", flush=True)
    except OSError as e:
        print(f"ROOT WRITE: FAILED - {e}", flush=True)

    session_id = os.environ[ENV_PARENT_SESSION_ID]
    parent_branch = os.environ[ENV_PARENT_BRANCH]
    task_id = os.environ[ENV_TASK_ID]

    validate_task_execution(session_id, task_id)

    git = GitClient()
    worktree = validate_task_worktree(git, session_id, task_id)
    task_branch = validate_task_branch(git, worktree, parent_branch, task_id)

    return start_implementation_session(session_id, task_id, task_branch, worktree)


# Task 실행 가능 여부 검증 =====================================================
# 해당 세션의 모든 TASK가 승인 됐고, 승인 이후 hash가 같으며,
# 존재해야하고 상태가 구현중이어야 함.
def validate_task_execution(session_id, task_id):
    database = Database()

    plan_hash = OutputParser().get_plan_hash(session_id, task_id, OUTPUT_PATH)

    with database.transaction() as connection:
        repository = SQLiteTaskRepository(connection)

        if not repository.is_approved(session_id):
            raise ValueError("전체 승인 후에만 수행할 수 있습니다.")

        task = repository.get_task(session_id, task_id)

        if task is None:
            raise ValueError("존재하지 않는 Task입니다.")

        if task.plan_hash != plan_hash:
            raise ValueError("승인 이후 작업 계획이 변경되었습니다.")

        if task.status != TaskStatus.IN_PROGRESS:
            raise ValueError("실행 중인 Task가 아닙니다.")


# Task worktree 검증 ==========================================================
# 현재 기대되는 worktree와 실제 구현 세션을 만들 worktree가 맞는지 검증
def validate_task_worktree(git, session_id, task_id):
    worktree = WORKTREE_PATH / session_id / task_id.lower()

    if git.get_worktree_path(worktree) != worktree.resolve():
        raise ValueError("지정된 Task worktree가 아닙니다.")

    if not git.is_same_repository(worktree, REPOSITORY_PATH):
        raise ValueError("다른 저장소의 worktree입니다.")

    return worktree


# Task 브랜치 검증 =============================================================
# 현재 기대되는 브랜치와 실제 구현 세션을 만들 브랜치가 맞는지 검증
def validate_task_branch(git, worktree, parent_branch, task_id):
    branch = git.get_current_branch(worktree)
    expected_branch = f"{parent_branch}-{task_id.lower()}"

    if branch != expected_branch:
        raise ValueError("올바른 Task 브랜치가 아닙니다.")

    return branch


# 구현 세션 실행 ===============================================================
def start_implementation_session(session_id, task_id, task_branch, worktree):
    environment = {
        **os.environ,
        ENV_SESSION_TYPE: SESSION_TYPE,
        ENV_TASK_BRANCH: task_branch,
    }

    prompt = PROMPT_TEMPLATE.format(
        skill_path=IMPLEMENTATION_SKILL_PATH.as_posix(),
        output_path=OUTPUT_PATH.as_posix(),
        session_id=session_id,
        task_id=task_id,
    )

    trust_config = f'projects."{worktree.resolve()}".trust_level="trusted"'

    return subprocess.run(
        [
            *CODEX_COMMAND,
            "-C", str(worktree),
            prompt,
        ],
        cwd=worktree,
        env=environment,
        check=False,
    ).returncode


# 진입점 =====================================================================
if __name__ == "__main__":
    raise SystemExit(main())