"""승인된 Task의 Git 세션을 시작한다. 저장소 루트에서 실행한다."""

import os
import json
import subprocess
import sys
from pathlib import Path

REPOSITORY_PATH = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(REPOSITORY_PATH / ".agents" / "skills" / "github"))
sys.path.insert(0, str(REPOSITORY_PATH / ".codex" / "hooks"))

from get_current_plan_hash_usecase import GetCurrentPlanHashUseCase
from git_client import GitClient
from harness.persist.database import Database
from harness.persist.sqlite_session_repository import SQLiteSessionRepository
from harness.domain.task import TaskStatus


def claim_task(database, session_id, task_id, repository_path):
    output_path = Path(repository_path) / ".agents" / "output"
    plan_hash = GetCurrentPlanHashUseCase().execute(session_id, task_id, output_path)
    with database.transaction() as connection:
        repository = SQLiteSessionRepository(connection)
        session = repository.find_by_id(session_id)
        if session is None:
            raise ValueError("존재하지 않는 Session입니다.")
        session.start_task(task_id, plan_hash, None)
        repository.save(session)


def list_ready_tasks(database, session_id):
    with database.transaction() as connection:
        session = SQLiteSessionRepository(connection).find_by_id(session_id)
        if session is None or not session.implementation_approved:
            raise ValueError("전체 승인된 계획이 아닙니다.")
        completed = {task.id for task in session.tasks if task.status == TaskStatus.COMPLETED}
        return sorted(
            task.id for task in session.tasks
            if task.status == TaskStatus.APPROVED and task.dependencies <= completed
        )


def main(session_id, task_id):
    git = GitClient()
    if git.get_worktree_path(Path.cwd()) != REPOSITORY_PATH:
        raise ValueError("저장소 루트에서만 Git 세션을 시작할 수 있습니다.")
    parent_branch = git.get_current_branch(REPOSITORY_PATH)

    database = Database()
    database.initialize()
    claim_task(database, session_id, task_id, REPOSITORY_PATH)

    environment = os.environ.copy()
    environment.update({
        "CODEX_SESSION_TYPE": "git",
        "CODEX_PARENT_SESSION_ID": session_id,
        "CODEX_PARENT_BRANCH": parent_branch,
        "CODEX_TASK_ID": task_id,
    })
    prompt = (
        f"당신은 {task_id}의 Git 세션입니다. 계획 브랜치는 {parent_branch}입니다. "
        ".agents/skills/github/SKILL.md를 읽고 Git 세션 절차를 따르세요. "
        f".agents/output/{session_id}에서 해당 Task 계획을 읽으세요."
    )
    return subprocess.run(
        ["codex", "exec", "-c", 'default_permissions="git"', "-C", str(REPOSITORY_PATH),
         "--model", "gpt-6-luna", prompt],
        cwd=REPOSITORY_PATH,
        env=environment,
        check=False,
    ).returncode


if __name__ == "__main__":
    if len(sys.argv) == 2:
        database = Database()
        database.initialize()
        print(json.dumps(list_ready_tasks(database, sys.argv[1])))
    elif len(sys.argv) == 3:
        raise SystemExit(main(sys.argv[1], sys.argv[2]))
    else:
        raise SystemExit("사용법: python3 -I .agents/skills/separate-plans/start_git_session.py SESSION_ID [TASK_ID]")
