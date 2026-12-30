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
REVIEW_SKILL_PATH = SKILLS_PATH / "review/SKILL.md"

MODEL = "gpt-6.1-sol"
PERMISSIONS = 'default_permissions="review"'
SESSION_TYPE = "review"

CODEX_COMMAND = (
    "codex", "exec",
    "--trust",
    "-c", PERMISSIONS,
    "--model", MODEL,
    "-c", 'model_reasoning_effort="medium"',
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

# 빌드========================================================================
def run_build(worktree, log_path):
    environment = {
        **os.environ,
        "GRADLE_USER_HOME": "/tmp/gradle-home",
    }

    with log_path.open("w", encoding="utf-8") as log:
        return subprocess.run(
            ["bash", "gradlew", "--no-daemon", "build"],
            cwd=worktree,
            env=environment,
            stdin=subprocess.DEVNULL,
            stdout=log,
            stderr=subprocess.STDOUT,
            text=True,
            check=False,
        )

# 메인 로직 ==================================================================
def main(session_id, task_id, instruction=""):
    print("[INFO] Review 실행 시작", file=sys.stderr, flush=True)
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

    result, log_path = start_review_session(task, parent_branch, worktree, instruction)

    agent_output = (result.stdout or "").strip()
    review_verdict = "BLOCKED"
    error_message = None

    # Agent의 논리 검토 결과 확인
    try:
        if result.returncode != 0:
            raise ValueError(
                f"Review Agent 실행 실패: 종료 코드 {result.returncode}"
            )

        review = json.loads(agent_output)

        if not isinstance(review, dict):
            raise ValueError("Review 결과는 JSON 객체여야 합니다.")

        if review.get("verdict") not in ("PASS", "FAIL", "BLOCKED"):
            raise ValueError("올바른 verdict가 없습니다.")

        if not isinstance(review.get("details"), str):
            raise ValueError("Review 결과에 details 문자열이 없습니다.")

        review_verdict = review["verdict"]

    except (ValueError, TypeError) as e:
        error_message = str(e)

    verdict = review_verdict
    build_exit_code = None
    build_log_path = None

    # 논리 검토가 PASS인 경우에만 빌드
    if review_verdict == "PASS":
        build_log_path = log_path.with_name(
            f"{task.id}-build-{uuid4().hex}.log"
        )

        try:
            build_result = run_build(worktree, build_log_path)
            build_exit_code = build_result.returncode

            if build_exit_code == 0:
                verdict = "PASS"
            else:
                verdict = "FAIL"
                error_message = "최종 빌드 실패. 빌드 로그를 확인하세요."

        except OSError as e:
            verdict = "BLOCKED"
            error_message = f"빌드를 실행할 수 없습니다: {e}"

    exit_code = {
        "PASS": 0,
        "FAIL": 1,
        "BLOCKED": 2,
    }[verdict]

    print(json.dumps({
        "success": verdict == "PASS",
        "verdict": verdict,
        "review_verdict": review_verdict,
        "session_id": task.session_id,
        "task_id": task.id,
        "branch": task.branch,
        "status": task.status.value,
        "exit_code": exit_code,
        "agent_exit_code": result.returncode,
        "agent_output": agent_output,
        "build_exit_code": build_exit_code,
        "build_log_path": (
            str(build_log_path) if build_log_path else None
        ),
        "log_path": str(log_path),
        "error": error_message,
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
        raise ValueError("IN_PROGRESS 상태의 TASK만 검토할 수 있습니다.")

    plan_hash = OutputParser().get_plan_hash(task.session_id, task.id, OUTPUT_PATH)

    if task.plan_hash != plan_hash:
        raise ValueError("승인 이후 계획이 변경되었습니다.")


# Workspace 검증 =============================================================
def validate_workspace(git, task, parent_branch, worktree):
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


# 리뷰 세션 실행 ===========================================================
def start_review_session(task, parent_branch, worktree, instruction):
    relative_worktree = worktree.relative_to(REPOSITORY_PATH)

    environment = {
        **os.environ,
        "CODEX_SESSION_TYPE": SESSION_TYPE,
    }

    prompt = (
        f"{REVIEW_SKILL_PATH}의 규칙을 준수하세요.\n"
        f"Task ID: {task.id}\n"
        f"계획 경로: {OUTPUT_PATH / task.session_id}\n"
        f"부모 브랜치: {parent_branch}\n"
        f"Task 브랜치: {task.branch}\n"
        f"검토 대상 Worktree: {relative_worktree}\n"
        "지정된 Worktree의 구현 결과를 검토하세요.\n"
        "커밋된 변경뿐 아니라 미커밋 및 미추적 파일도 검토하세요.\n"
        f"추가 검토 요청: {instruction}\n"
        "코드를 직접 수정하지 마세요.\n"
        "테스트와 빌드는 직접 실행하지 마세요.\n"
        "최종 응답은 코드 블록 없이 JSON 객체 하나로만 반환하세요.\n"
        "verdict는 PASS, FAIL, BLOCKED 중 하나여야 합니다.\n"
        "details에는 판단 근거, 발견한 지적사항 전체와 수정 방향, "
        "수행하지 못한 검증을 작성하세요.\n"
        '응답 형식: {"verdict": "PASS", "details": "검토 결과 전체"}'
    )

    print(f"[INFO] Model: {MODEL}", file=sys.stderr, flush=True)
    print(f"[INFO] Permissions: {PERMISSIONS}", file=sys.stderr, flush=True)
    print(f"[INFO] Agent 실행 경로: {REPOSITORY_PATH}", file=sys.stderr, flush=True)
    print(f"[INFO] 검토 대상 Worktree: {relative_worktree}", file=sys.stderr, flush=True)

    if instruction:
        print(f"[INFO] 추가 검토 요청: {instruction}", file=sys.stderr, flush=True)

    print("[INFO] Review Agent 실행 시작", file=sys.stderr, flush=True)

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
            check=False,
        )

    print("[INFO] Review Agent 실행 종료", file=sys.stderr, flush=True)

    return result, log_path


# 진입점 =====================================================================
if __name__ == "__main__":
    try:
        sys.exit(main(*sys.argv[1:]))

    except Exception as e:
        print("[ERROR] Review 실행 실패", file=sys.stderr, flush=True)

        traceback.print_exc(file=sys.stderr)

        print(json.dumps({
            "success": False,
            "exit_code": 1,
            "error_type": type(e).__name__,
            "error_output": str(e),
        }, ensure_ascii=False))

        sys.exit(1)