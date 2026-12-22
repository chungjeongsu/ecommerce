import json
import os
import subprocess
import sys
from pathlib import Path


# 설정 =======================================================================
SCRIPT_PATH = Path(__file__).resolve().parent
REPOSITORY_PATH = SCRIPT_PATH.parents[2]
WORKTREE_PATH = REPOSITORY_PATH / ".worktree"
HOOKS_PATH = REPOSITORY_PATH / ".codex/hooks"
OUTPUT_PATH = REPOSITORY_PATH / ".agents/output"
SKILLS_PATH = REPOSITORY_PATH / ".agents/skills"
SEPARATE_PLANS_PATH = SKILLS_PATH / "separate-plans"
IMPLEMENTATION_SKILL_PATH = SKILLS_PATH / "implementation/SKILL.md"

MODEL = "gpt-6-luna"
PERMISSIONS = 'default_permissions="implementation"'
SESSION_TYPE = "implementation"

CODEX_COMMAND = ("codex", "exec", "--trust", "-c", PERMISSIONS, "--model", MODEL)


# 모듈 import ================================================================
sys.path.insert(0, str(HOOKS_PATH))
sys.path.insert(0, str(SEPARATE_PLANS_PATH))

from harness.persist.database import Database
from harness.persist.sqlite_task_repository import SQLiteTaskRepository
from harness.domain.task import TaskStatus
from harness.domain.TaskDependencyPolicy import TaskDependencyPolicy
from output_parser import OutputParser


# 메인 로직 ==================================================================
def main(session_id, task_id, instruction=""):
    task = get_task(session_id, task_id)

    worktree = WORKTREE_PATH / session_id / task_id.lower()

    validate_worktree(worktree)
    validate_branch(worktree, task.branch)

    result = start_implementation_session(task, worktree, instruction)

    print(json.dumps({
        "success": result.returncode == 0,
        "session_id": task.session_id,
        "task_id": task.id,
        "branch": task.branch,
        "worktree": str(worktree),
        "status": task.status.value,
        "exit_code": result.returncode,
        "agent_output": result.stdout.strip(),
    }, ensure_ascii=False))

    return result.returncode


# TASK 객체 조회 ==============================================================
def get_task(session_id, task_id):
    database = Database()
    with database.transaction() as connection:
        repository = SQLiteTaskRepository(connection)

        return validate_task(repository, session_id, task_id)


# TASK 검증 ==================================================================
def validate_task(repository, session_id, task_id):
    task = repository.get_task(session_id, task_id)

    if task is None:
        raise ValueError("존재하지 않는 TASK입니다.")

    if task.status != TaskStatus.IN_PROGRESS:
        raise ValueError("IN_PROGRESS 상태의 TASK만 실행할 수 있습니다.")

    tasks = repository.list_tasks(session_id)

    TaskDependencyPolicy().ensure_executable(task, tasks)

    plan_hash = OutputParser().get_plan_hash(session_id, task_id, OUTPUT_PATH)

    if task.plan_hash != plan_hash:
        raise ValueError("승인 이후 계획이 변경되었습니다.")

    return task


# Worktree 검증 ===============================================================
def validate_worktree(worktree):
    if not worktree.is_dir():
        raise ValueError("Worktree가 존재하지 않습니다.")

    actual_worktree = subprocess.check_output(
        ["git", "rev-parse", "--show-toplevel"],
        cwd=worktree,
        text=True,
    ).strip()

    if Path(actual_worktree).resolve() != worktree.resolve():
        raise ValueError("지정된 Worktree가 아닙니다.")

    common_git_dir = subprocess.check_output(
        ["git", "rev-parse", "--git-common-dir"],
        cwd=worktree,
        text=True,
    ).strip()

    common_git_dir = Path(common_git_dir)

    if not common_git_dir.is_absolute():
        common_git_dir = worktree / common_git_dir

    if common_git_dir.resolve() != (REPOSITORY_PATH / ".git").resolve():
        raise ValueError("다른 저장소의 Worktree입니다.")


# 브랜치 검증 =================================================================

def validate_branch(worktree, task_branch):
    current_branch = subprocess.check_output(
        ["git", "symbolic-ref", "--short", "HEAD"],
        cwd=worktree,
        text=True,
    ).strip()

    if current_branch != task_branch:
        raise ValueError("등록된 TASK 브랜치가 아닙니다.")


# 구현 세션 실행 ==============================================================

def start_implementation_session(task, worktree, instruction):
    environment = {
        **os.environ,
        "CODEX_SESSION_TYPE": SESSION_TYPE,
        "CODEX_PARENT_SESSION_ID": task.session_id,
        "CODEX_TASK_ID": task.id,
        "CODEX_TASK_BRANCH": task.branch,
    }

    prompt = (
        f"{IMPLEMENTATION_SKILL_PATH}의 규칙을 준수하세요.\n"
        f"{OUTPUT_PATH / task.session_id}에서 "
        f"{task.id}의 승인된 계획을 읽고 구현하세요.\n"
        "현재 Worktree에서 해당 TASK의 코드와 테스트만 작성하세요.\n"
        "커밋, 푸시, PR 생성 및 병합은 수행하지 마세요.\n"
        f"추가 요청: {instruction}\n"
        "구현 결과와 테스트 결과를 반환하세요."
    )

    subprocess.run(["id"], check=False)
    subprocess.run(["docker", "info"], check=False)

    return subprocess.run(
        [
            *CODEX_COMMAND,
            "-C", str(worktree),
            prompt,
        ],
        cwd=worktree,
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