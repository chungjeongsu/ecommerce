import json
import argparse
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
IMPLEMENTATION_SKILL_PATH = SKILLS_PATH / "implementation/SKILL.md"

MODEL = "gpt-6.1-sol"
MODEL_REASONING_EFFORT = 'model_reasoning_effort="medium"'
PERMISSIONS = 'default_permissions="implementation"'
SESSION_TYPE = "implementation"

CODEX_COMMAND = ("codex", "exec", "--trust", "-c", PERMISSIONS, "--model", MODEL, "-c", MODEL_REASONING_EFFORT)


# 모듈 import ================================================================
sys.path.insert(0, str(HOOKS_PATH))
sys.path.insert(0, str(SEPARATE_PLANS_PATH))

from harness.persist.database import Database
from harness.persist.sqlite_task_repository import SQLiteTaskRepository
from harness.domain.task import TaskStatus
from harness.domain.TaskDependencyPolicy import TaskDependencyPolicy
from output_parser import OutputParser

# 메인 로직 ==================================================================
def main(session_id, task_id, instruction="", resume_session_id=None):
    print(f"[INFO] Implementation 실행 시작", flush=True)
    print(f"[INFO] Session ID: {session_id}", flush=True)
    print(f"[INFO] Task ID: {task_id}", flush=True)
    print(f"[INFO] 추가 요청: {instruction}", flush=True)

    task = get_task(session_id, task_id)

    print(f"[INFO] TASK 검증 완료: {task.status.value}", flush=True)

    worktree = WORKTREE_PATH / session_id / task_id.lower()

    print(f"[INFO] Worktree: {worktree}", flush=True)

    validate_worktree(worktree)
    print("[INFO] Worktree 검증 완료", flush=True)

    validate_branch(worktree, task.branch)
    print(f"[INFO] Branch 검증 완료: {task.branch}", flush=True)

    result, log_path = start_implementation_session(task, worktree, instruction, resume_session_id)

    implementation_session_id = resume_session_id
    agent_output = ""

    for line in (result.stdout or "").splitlines():
        if not line.strip():
            continue

        event = json.loads(line)

        if event.get("type") == "thread.started":
            implementation_session_id = event["thread_id"]

        elif event.get("type") == "item.completed":
            item = event.get("item", {})
            if item.get("type") == "agent_message":
                agent_output = item["text"]

    if result.returncode == 0 and not implementation_session_id:
        raise RuntimeError("실행 결과에 Codex 세션 ID가 없습니다.")

    print(f"[INFO] Codex 종료 코드: {result.returncode}", flush=True)

    print(json.dumps({
        "success": result.returncode == 0,
        "session_id": task.session_id,
        "implementation_session_id": implementation_session_id,
        "task_id": task.id,
        "branch": task.branch,
        "worktree": str(worktree),
        "status": task.status.value,
        "exit_code": result.returncode,
        "agent_output": agent_output,
        "log_path": str(log_path),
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

    print(f"[INFO] TASK 조회 완료: {task.id}", flush=True)
    print(f"[INFO] TASK 상태: {task.status.value}", flush=True)

    if task.status != TaskStatus.IN_PROGRESS:
        raise ValueError("IN_PROGRESS 상태의 TASK만 실행할 수 있습니다.")

    tasks = repository.list_tasks(session_id)

    TaskDependencyPolicy().ensure_executable(task, tasks)
    print("[INFO] 선행 TASK 의존 관계 검증 완료", flush=True)

    plan_hash = OutputParser().get_plan_hash(session_id, task_id, OUTPUT_PATH)

    if task.plan_hash != plan_hash:
        raise ValueError("승인 이후 계획이 변경되었습니다.")

    print("[INFO] 승인 계획 Hash 검증 완료", flush=True)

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

def start_implementation_session(task, worktree, instruction, resume_session_id=None):
    environment = {
        **os.environ,
        "GRADLE_USER_HOME": "/tmp/gradle-home",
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

    base_command = [
        *CODEX_COMMAND,
        "-C", str(worktree),
    ]

    if resume_session_id:
        command = [
            *base_command,
            "resume",
            "--json",
            resume_session_id,
            instruction,
        ]
    else:
        command = [*base_command, "--json", prompt]

    print("[INFO] Implementation Agent 실행 준비", flush=True)
    print(f"[INFO] Worktree: {worktree}", flush=True)
    print(f"[INFO] Model: {MODEL}", flush=True)
    print(f"[INFO] Permissions: {PERMISSIONS}", flush=True)
    print(f"[INFO] Prompt:\n{prompt}", flush=True)

    print("[INFO] Implementation Agent 실행 시작", flush=True)

    log_directory = OUTPUT_PATH / task.session_id / "logs"
    log_directory.mkdir(parents=True, exist_ok=True)
    log_path = log_directory / f"{task.id}-{SESSION_TYPE}-{uuid4().hex}.log"

    with log_path.open("w", encoding="utf-8") as log:
        result = subprocess.run(
            command,
            cwd=worktree,
            env=environment,
            stdout=subprocess.PIPE,
            stderr=log,
            text=True,
            check=False,
        )

    print("[INFO] Implementation Agent 실행 종료", flush=True)

    return result, log_path


# 진입점 =====================================================================
if __name__ == "__main__":
    try:
        parser = argparse.ArgumentParser()
        parser.add_argument("session_id")
        parser.add_argument("task_id")
        parser.add_argument("instruction", nargs="?", default="")
        parser.add_argument("--resume", dest="resume_session_id")

        args = parser.parse_args()

        sys.exit(main(
            args.session_id,
            args.task_id,
            args.instruction,
            resume_session_id=args.resume_session_id,
        ))

    except Exception as e:
        print("[ERROR] Implementation 실행 실패", flush=True)
        traceback.print_exc(file=sys.stderr)

        print(json.dumps({
            "success": False,
            "exit_code": 1,
            "error_type": type(e).__name__,
            "error_output": str(e),
        }, ensure_ascii=False))

        sys.exit(1)