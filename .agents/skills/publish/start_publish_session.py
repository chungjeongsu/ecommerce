import json
import os
import traceback
import subprocess
import sys
from pathlib import Path
from uuid import uuid4


# 설정 =======================================================================
SCRIPT_PATH = Path(__file__).resolve().parent
REPOSITORY_PATH = SCRIPT_PATH.parents[2]
WORKTREE_PATH = REPOSITORY_PATH / ".worktree"
HOOKS_PATH = REPOSITORY_PATH / ".codex/hooks"
OUTPUT_PATH = REPOSITORY_PATH / ".agents/output"
SKILLS_PATH = REPOSITORY_PATH / ".agents/skills"
SEPARATE_PLANS_PATH = SKILLS_PATH / "separate-plans"
GITHUB_PATH = SKILLS_PATH / "github"
PUBLISH_SKILL_PATH = SKILLS_PATH / "publish/SKILL.md"

MODEL = "gpt-6.1-sol"
PERMISSIONS = 'default_permissions="publish"'
SESSION_TYPE = "publish"

CODEX_COMMAND = (
    "codex", "exec",
    "--trust",
    "-c", PERMISSIONS,
    "--model", MODEL,
    "-c", 'model_reasoning_effort="low"',
)


# 모듈 import ================================================================
sys.path.insert(0, str(HOOKS_PATH))
sys.path.insert(0, str(SEPARATE_PLANS_PATH))
sys.path.insert(0, str(GITHUB_PATH))

from harness.persist.database import Database
from harness.persist.sqlite_task_repository import SQLiteTaskRepository
from harness.domain.task import TaskStatus
from output_parser import OutputParser
from repository import GitClient


# 메인 로직 ==================================================================
def main(session_id, task_id):
    print("[INFO] Publish 실행 시작", file=sys.stderr, flush=True)
    print(f"[INFO] Session ID: {session_id}", file=sys.stderr, flush=True)
    print(f"[INFO] Task ID: {task_id}", file=sys.stderr, flush=True)

    task = get_task(session_id, task_id)

    print(f"[INFO] 현재 TASK 상태: {task.status.value}", file=sys.stderr, flush=True)

    validate_task(task)

    print("[INFO] TASK 상태 및 승인 계획 검증 완료", file=sys.stderr, flush=True)

    git = GitClient()

    parent_branch = git.get_current_branch(REPOSITORY_PATH)
    worktree = WORKTREE_PATH / session_id / task_id.lower()

    print(f"[INFO] Parent Branch: {parent_branch}", file=sys.stderr, flush=True)
    print(f"[INFO] Task Branch: {task.branch}", file=sys.stderr, flush=True)
    print(f"[INFO] Worktree: {worktree}", file=sys.stderr, flush=True)

    validate_workspace(git, task, parent_branch, worktree)

    print("[INFO] Workspace 검증 완료", file=sys.stderr, flush=True)

    result, log_path = start_publish_session(task, parent_branch, worktree)

    print(f"[INFO] Codex 종료 코드: {result.returncode}", file=sys.stderr, flush=True)

    print("[INFO] DB에서 최신 TASK 상태 조회", file=sys.stderr, flush=True)

    completed_task = get_task(session_id, task_id)

    completed = completed_task.status == TaskStatus.COMPLETED

    print(f"[INFO] 최종 TASK 상태: {completed_task.status.value}", file=sys.stderr, flush=True)
    print(f"[INFO] PR Number: {completed_task.pr_number}", file=sys.stderr, flush=True)

    success = result.returncode == 0 and completed
    exit_code = 0 if success else 1

    if result.returncode != 0:
        print("[ERROR] Publish Agent 비정상 종료", file=sys.stderr, flush=True)

    if not completed:
        print("[ERROR] TASK가 COMPLETED 상태로 전환되지 않았습니다.",file=sys.stderr, flush=True)

    if success:
        print("[INFO] Publish 실행 성공", file=sys.stderr, flush=True)

    print(json.dumps({
        "success": success,
        "session_id": completed_task.session_id,
        "task_id": completed_task.id,
        "branch": completed_task.branch,
        "pr_number": completed_task.pr_number,
        "status": completed_task.status.value,
        "exit_code": exit_code,
        "agent_output": (result.stdout or "").strip(),
        "log_path": str(log_path),
    }, ensure_ascii=False))

    return exit_code


# TASK 객체 조회 ==============================================================
def get_task(session_id, task_id):
    database = Database()
    with database.transaction() as connection:
        repository = SQLiteTaskRepository(connection)
        task = repository.get_task(session_id, task_id)
        if task is None:
            raise ValueError("존재하지 않는 TASK입니다.")

        return task


# TASK 검증 ==================================================================
def validate_task(task):
    if task.status != TaskStatus.IN_PROGRESS:
        raise ValueError("IN_PROGRESS 상태의 TASK만 수행할 수 있습니다.")

    plan_hash = OutputParser().get_plan_hash(
        task.session_id, task.id, OUTPUT_PATH
    )

    if task.plan_hash != plan_hash:
        raise ValueError("승인 이후 계획이 변경되었습니다.")


# Workspace 검증 =============================================================
def validate_workspace(git, task, parent_branch, worktree):
    if parent_branch == "main":
        raise ValueError("main 브랜치를 대상으로 수행할 수 없습니다.")

    expected_branch = f"{parent_branch}-{task.id.lower()}"

    if task.branch != expected_branch:
        raise ValueError("등록된 TASK 브랜치가 아닙니다.")

    if not worktree.is_dir():
        raise ValueError("Worktree가 존재하지 않습니다.")

    if git.get_worktree_path(worktree) != worktree.resolve():
        raise ValueError("지정된 Worktree가 아닙니다.")

    if not git.is_same_repository(worktree, REPOSITORY_PATH):
        raise ValueError("다른 Repository의 Worktree입니다.")

    if git.get_current_branch(worktree) != task.branch:
        raise ValueError("지정된 브랜치가 아닙니다.")


# Publish 세션 실행 ===========================================================
def start_publish_session(task, parent_branch, worktree):
    environment = {
        **os.environ,
        "CODEX_SESSION_TYPE": SESSION_TYPE,
        "CODEX_PARENT_SESSION_ID": task.session_id,
        "CODEX_PARENT_BRANCH": parent_branch,
        "CODEX_TASK_ID": task.id,
    }

    prompt = (
        f"{PUBLISH_SKILL_PATH}의 규칙을 준수하세요.\n"
        f"Task ID: {task.id}\n"
        f"계획 경로: {OUTPUT_PATH / task.session_id}\n"
        f"부모 브랜치: {parent_branch}\n"
        f"Task 브랜치: {task.branch}\n"
        f"Worktree: {worktree}\n"
        "승인된 계획에 따라 커밋, 푸시, PR 생성 및 병합을 수행하세요.\n"
        "병합은 지정된 Worktree에서 독립적인 gh pr merge 명령으로 수행하세요.\n"
        "코드 및 DB 상태를 직접 수정하지 마세요.\n"
        "작업 결과를 반환하세요."
    )

    print(f"[INFO] Model: {MODEL}", file=sys.stderr, flush=True)
    print(f"[INFO] Permissions: {PERMISSIONS}", file=sys.stderr, flush=True)
    print(f"[INFO] Agent 실행 경로: {REPOSITORY_PATH}", file=sys.stderr, flush=True)
    print("[INFO] Publish Agent 실행 시작", file=sys.stderr, flush=True)

    log_directory = OUTPUT_PATH / task.session_id / "logs"
    log_directory.mkdir(parents=True, exist_ok=True)
    log_path = log_directory / f"{task.id}-{SESSION_TYPE}-{uuid4().hex}.log"

    with log_path.open("w", encoding="utf-8") as log:
        result = subprocess.run(
            [
                *CODEX_COMMAND,
                "-C", str(REPOSITORY_PATH),
                prompt,
            ],
            cwd=REPOSITORY_PATH,
            env=environment,
            stdout=subprocess.PIPE,
            stderr=log,
            text=True,
            check=False
        )

    print("[INFO] Publish Agent 실행 종료", file=sys.stderr, flush=True)
    return result, log_path


# 진입점 =====================================================================
if __name__ == "__main__":
    try:
        sys.exit(main(*sys.argv[1:]))

    except Exception as e:
        print("[ERROR] Publish 실행 실패",
              file=sys.stderr, flush=True)

        traceback.print_exc(file=sys.stderr)

        print(json.dumps({
            "success": False,
            "exit_code": 1,
            "error_type": type(e).__name__,
            "error_output": str(e),
        }, ensure_ascii=False))

        sys.exit(1)