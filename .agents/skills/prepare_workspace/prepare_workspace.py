import json
import traceback
import subprocess
import sys
from pathlib import Path


# 설정 =======================================================================
SCRIPT_PATH = Path(__file__).resolve().parent
REPOSITORY_PATH = SCRIPT_PATH.parents[2]
WORKTREE_PATH = REPOSITORY_PATH / ".worktree"
HOOKS_PATH = REPOSITORY_PATH / ".codex/hooks"
OUTPUT_PATH = REPOSITORY_PATH / ".agents/output"
SEPARATE_PLANS_PATH = REPOSITORY_PATH / ".agents/skills/separate-plans"


# 모듈 import ================================================================
sys.path.insert(0, str(HOOKS_PATH))
sys.path.insert(0, str(SEPARATE_PLANS_PATH))

from harness.persist.database import Database
from harness.persist.sqlite_task_repository import SQLiteTaskRepository
from harness.domain.task import TaskStatus
from harness.domain.TaskDependencyPolicy import TaskDependencyPolicy
from output_parser import OutputParser

# 메인 로직 ==================================================================
def main(session_id, task_id):
    print("[INFO] Workspace 준비 시작", file=sys.stderr, flush=True)
    print(f"[INFO] Session ID: {session_id}", file=sys.stderr, flush=True)
    print(f"[INFO] Task ID: {task_id}", file=sys.stderr, flush=True)

    task = get_task(session_id, task_id)

    print(f"[INFO] TASK 검증 완료: {task.status.value}", file=sys.stderr, flush=True)

    parent_branch = get_current_branch()
    task_branch = f"{parent_branch}-{task_id.lower()}"
    worktree = WORKTREE_PATH / session_id / task_id.lower()

    print(f"[INFO] Parent Branch: {parent_branch}", file=sys.stderr, flush=True)
    print(f"[INFO] Task Branch: {task_branch}", file=sys.stderr, flush=True)
    print(f"[INFO] Worktree: {worktree}", file=sys.stderr, flush=True)

    validate_workspace(task_branch, worktree)

    print("[INFO] Workspace 검증 완료", file=sys.stderr, flush=True)

    create_worktree(parent_branch, task_branch, worktree)

    print("[INFO] Worktree 생성 완료", file=sys.stderr, flush=True)

    update_task_status(task, task_branch)

    print(f"[INFO] TASK 상태 변경 완료: {task.status.value}", file=sys.stderr, flush=True)

    print(json.dumps({
        "success": True,
        "exit_code": 0,
        "session_id": task.session_id,
        "task_id": task.id,
        "branch": task.branch,
        "worktree": str(worktree),
        "status": task.status.value,
    }, ensure_ascii=False))

    return 0


# TASK 객체 조회 ==============================================================
def get_task(session_id, task_id):
    database = Database()

    with database.transaction() as connection:
        repository = SQLiteTaskRepository(connection)

        return validate_task(repository, session_id, task_id)


# TASK 상태 변경 ==============================================================
def update_task_status(task, task_branch):
    database = Database()

    with database.transaction() as connection:
        repository = SQLiteTaskRepository(connection)

        task.change_status_to_in_progress(task_branch)

        repository.save_task(task)


# TASK 검증 ==================================================================
def validate_task(repository, session_id, task_id):
    task = repository.get_task(session_id, task_id)

    if task is None:
        raise ValueError("존재하지 않는 TASK입니다.")

    if task.status != TaskStatus.APPROVED:
        raise ValueError("APPROVED 상태의 TASK만 실행할 수 있습니다.")

    tasks = repository.list_tasks(session_id)

    TaskDependencyPolicy().ensure_executable(task, tasks)

    plan_hash = OutputParser().get_plan_hash(session_id, task_id, OUTPUT_PATH)

    if task.plan_hash != plan_hash:
        raise ValueError("승인 이후 계획이 변경되었습니다.")

    return task


# 현재 브랜치 조회 ============================================================
def get_current_branch():
    return subprocess.check_output(
        ["git", "symbolic-ref", "--short", "HEAD"],
        cwd=REPOSITORY_PATH,
        text=True,
    ).strip()


# 브랜치 존재 여부 확인 =======================================================
def branch_exists(task_branch):
    result = subprocess.run(
        [
            "git", "show-ref", "--verify", "--quiet",
            f"refs/heads/{task_branch}",
        ],
        cwd=REPOSITORY_PATH,
    )

    if result.returncode not in (0, 1):
        raise RuntimeError("브랜치 조회에 실패했습니다.")

    return result.returncode == 0


# Workspace 검증 =============================================================
def validate_workspace(task_branch, worktree):
    if branch_exists(task_branch):
        raise ValueError("이미 존재하는 브랜치입니다.")

    if worktree.exists():
        raise ValueError("이미 존재하는 Worktree입니다.")


# Worktree 및 브랜치 생성 =====================================================
def create_worktree(parent_branch, task_branch, worktree):
    worktree.parent.mkdir(parents=True, exist_ok=True)

    print("[INFO] git fetch origin 실행", file=sys.stderr, flush=True)

    subprocess.run(
        ["git", "fetch", "origin"],
        cwd=REPOSITORY_PATH,
        stdout=sys.stderr,
        check=True,
    )

    print("[INFO] git fetch 완료", file=sys.stderr, flush=True)
    print(f"[INFO] Worktree 생성 시작: {task_branch}", file=sys.stderr, flush=True)

    subprocess.run(
        [
            "git", "worktree", "add",
            "-b", task_branch,
            str(worktree),
            f"origin/{parent_branch}",
        ],
        cwd=REPOSITORY_PATH,
        stdout=sys.stderr,
        check=True,
    )


# 진입점 =====================================================================
if __name__ == "__main__":
    try:
        sys.exit(main(*sys.argv[1:]))

    except Exception as e:
        traceback.print_exc(file=sys.stderr)

        print(json.dumps({
            "success": False,
            "exit_code": 1,
            "error_type": type(e).__name__,
            "error_output": str(e),
        }, ensure_ascii=False))

        sys.exit(1)