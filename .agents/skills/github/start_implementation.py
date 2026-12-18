"""Git 세션이 준비한 Task worktree에서 구현 세션을 실행한다."""

import os
import re
import subprocess
import sys
from pathlib import Path

SKILL_PATH = Path(__file__).resolve().parent
REPOSITORY_PATH = SKILL_PATH.parents[2]
sys.path.insert(0, str(SKILL_PATH))
sys.path.insert(0, str(REPOSITORY_PATH / ".codex" / "hooks"))

from get_current_plan_hash_usecase import GetCurrentPlanHashUseCase
from git_client import GitClient
from harness.persist.database import Database
from harness.persist.sqlite_session_repository import SQLiteSessionRepository


def register_task_branch(database, session_id, task_id, branch, repository_path):
    plan_hash = GetCurrentPlanHashUseCase().execute(
        session_id, task_id, Path(repository_path) / ".agents" / "output"
    )
    with database.transaction() as connection:
        repository = SQLiteSessionRepository(connection)
        session = repository.find_by_id(session_id)
        if session is None:
            raise ValueError("존재하지 않는 Session입니다.")
        session.ensure_task_running(task_id, plan_hash, branch)
        repository.save(session)


def main(task_id):
    if os.environ.get("CODEX_SESSION_TYPE") != "git":
        raise ValueError("Git 세션에서만 구현 세션을 시작할 수 있습니다.")
    if not re.fullmatch(r"TASK-[0-9]{3}", task_id):
        raise ValueError("잘못된 Task ID입니다.")
    if os.environ.get("CODEX_TASK_ID") != task_id:
        raise ValueError("현재 Git 세션의 Task ID가 아닙니다.")

    parent_session_id = os.environ.get("CODEX_PARENT_SESSION_ID")
    parent_branch = os.environ.get("CODEX_PARENT_BRANCH")
    if not parent_session_id or not re.fullmatch(r"[a-zA-Z0-9_-]+", parent_session_id):
        raise ValueError("부모 Session ID가 필요합니다.")
    if not parent_branch:
        raise ValueError("계획 브랜치가 필요합니다.")

    git = GitClient()
    if git.get_worktree_path(Path.cwd()) != REPOSITORY_PATH:
        raise ValueError("저장소 루트에서 실행해야 합니다.")

    worktree = REPOSITORY_PATH / ".worktree" / task_id
    if git.get_worktree_path(worktree) != worktree.resolve():
        raise ValueError("지정된 Task worktree가 아닙니다.")
    if not git.is_same_repository(worktree, REPOSITORY_PATH):
        raise ValueError("다른 저장소의 worktree입니다.")

    task_branch = git.get_current_branch(worktree)
    if task_branch == parent_branch:
        raise ValueError("Task 브랜치가 계획 브랜치와 같습니다.")

    plan_paths = list((REPOSITORY_PATH / ".agents" / "output" / parent_session_id).glob(f"{task_id}-*.md"))
    if len(plan_paths) != 1:
        raise ValueError("Task 계획 파일은 하나만 존재해야 합니다.")
    plan_path = Path("..") / ".." / ".agents" / "output" / parent_session_id / plan_paths[0].name

    database = Database()
    register_task_branch(database, parent_session_id, task_id, task_branch, REPOSITORY_PATH)

    environment = os.environ.copy()
    environment.update({
        "CODEX_SESSION_TYPE": "implementation",
        "CODEX_TASK_BRANCH": task_branch,
    })
    prompt = (
        f"../../.agents/skills/implementation/SKILL.md를 읽고 {task_id}만 구현하세요. "
        f"계획 파일은 {plan_path.as_posix()}입니다. "
        "코드 수정·테스트·빌드 결과를 Git 세션에 반환하세요."
    )
    return subprocess.run(
        ["codex", "exec", "-c", 'default_permissions="implementation"', "-C", str(worktree),
         "--model", "gpt-6-luna", prompt],
        cwd=worktree,
        env=environment,
        check=False,
    ).returncode


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("사용법: python3 -I .agents/skills/github/start_implementation.py TASK_ID")
    raise SystemExit(main(sys.argv[1]))
