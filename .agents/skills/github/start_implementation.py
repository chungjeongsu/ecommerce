"""Git 세션이 준비한 Task worktree에서 구현 세션을 실행한다."""

import os
import re
import subprocess
import sys
from pathlib import Path

SKILL_PATH = Path(__file__).resolve().parent
REPOSITORY_PATH = SKILL_PATH.parents[2]
sys.path.insert(0, str(SKILL_PATH))
sys.path.insert(0, str(REPOSITORY_PATH / ".agents" / "skills" / "separate-plans"))
sys.path.insert(0, str(REPOSITORY_PATH / ".codex" / "hooks"))

from output_parser import OutputParser
from repository import GitClient
from harness.persist.database import Database
from harness.persist.sqlite_task_repository import SQLiteTaskRepository
from harness.domain.task import TaskStatus


def main(task_id):
    _validate_task_identity(task_id)
    parent_session_id, parent_branch = _validate_parent_session_and_branch()
    git = GitClient()
    worktree = _validate_task_worktree(git, task_id)
    task_branch = _validate_task_branch(git, worktree, parent_branch)
    plan_path = _find_task_plan(parent_session_id, task_id)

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


def register_task_branch(database, session_id, task_id, branch, repository_path):
    plan_hash = OutputParser().get_plan_hash(session_id, task_id, Path(repository_path) / ".agents" / "output")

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
        if task.branch is None:
            task.register_branch(branch)
        elif task.branch != branch:
            raise ValueError("등록된 Task Branch가 아닙니다.")
        repository.save_task(task)


def _validate_task_identity(task_id):
    if not re.fullmatch(r"TASK-[0-9]{3}", task_id):
        raise ValueError("잘못된 Task ID입니다.")
    if os.environ.get("CODEX_TASK_ID") != task_id:
        raise ValueError("현재 Git 세션의 Task ID가 아닙니다.")


def _validate_parent_session_and_branch():
    session_id = os.environ.get("CODEX_PARENT_SESSION_ID")
    branch = os.environ.get("CODEX_PARENT_BRANCH")
    if not session_id or not re.fullmatch(r"[a-zA-Z0-9_-]+", session_id):
        raise ValueError("부모 Session ID가 필요합니다.")
    if not branch:
        raise ValueError("계획 브랜치가 필요합니다.")
    return session_id, branch


def _validate_task_worktree(git, task_id):
    worktree = REPOSITORY_PATH / ".worktree" / task_id
    if git.get_worktree_path(worktree) != worktree.resolve():
        raise ValueError("지정된 Task worktree가 아닙니다.")
    if not git.is_same_repository(worktree, REPOSITORY_PATH):
        raise ValueError("다른 저장소의 worktree입니다.")
    return worktree


def _validate_task_branch(git, worktree, parent_branch):
    branch = git.get_current_branch(worktree)
    if branch == parent_branch:
        raise ValueError("Task 브랜치가 계획 브랜치와 같습니다.")
    return branch


def _find_task_plan(session_id, task_id):
    plan_paths = list((REPOSITORY_PATH / ".agents" / "output" / session_id).glob(f"{task_id}-*.md"))
    if len(plan_paths) != 1:
        raise ValueError("Task 계획 파일은 하나만 존재해야 합니다.")
    return Path("..") / ".." / ".agents" / "output" / session_id / plan_paths[0].name


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("사용법: python3 -I .agents/skills/github/start_implementation.py TASK_ID")
    raise SystemExit(main(sys.argv[1]))
