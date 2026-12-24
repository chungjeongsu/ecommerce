import json
import subprocess
from pathlib import Path

from harness.domain.task import TaskStatus
from harness.persist.sqlite_task_repository import SQLiteTaskRepository


# 경로 설정 ==================================================================
SCRIPT_PATH = Path(__file__).resolve().parent
REPOSITORY_PATH = SCRIPT_PATH.parents[5]
WORKTREE_PATH = REPOSITORY_PATH / ".worktree"


# PR 병합 후 처리 =============================================================
def handle_gh_pr_merge(database, session_id, parent_branch, task_id, task):
    if not task.branch:
        raise ValueError("Task Branch가 등록되지 않았습니다.")

    worktree = WORKTREE_PATH / session_id / task_id.lower()

    validate_worktree(worktree, task.branch)

    merged_pr_number = find_merged_pr(worktree, task.branch, parent_branch)

    if merged_pr_number is None:
        return

    #validate_ci(worktree, merged_pr_number)

    return complete_task(database, session_id, task_id, task.branch, merged_pr_number)


# Worktree 검증 ===============================================================
def validate_worktree(worktree, task_branch):
    repository_git_dir = Path(run_git(REPOSITORY_PATH, "rev-parse", "--absolute-git-dir")).resolve()

    worktree_git_dir = Path(run_git(worktree, "rev-parse", "--git-common-dir"))

    if not worktree_git_dir.is_absolute():
        worktree_git_dir = worktree / worktree_git_dir

    if worktree_git_dir.resolve() != repository_git_dir:
        raise ValueError("지정된 Repository가 아닙니다.")

    actual_worktree = Path(run_git(worktree, "rev-parse", "--show-toplevel")).resolve()

    if actual_worktree != worktree.resolve():
        raise ValueError("지정된 Worktree가 아닙니다.")

    current_branch = run_git(worktree, "symbolic-ref", "--short", "HEAD")

    if current_branch != task_branch:
        raise ValueError("지정된 Branch가 아닙니다.")

    if run_git(worktree, "status", "--porcelain"):
        raise ValueError("커밋되지 않은 변경 사항이 존재합니다.")


# 병합된 PR 조회 ===============================================================
def find_merged_pr(worktree, task_branch, parent_branch):
    commit_hash = run_git(worktree, "rev-parse", "HEAD")

    prs = run_gh(
        worktree,
        "pr", "list",
        "--head", task_branch,
        "--base", parent_branch,
        "--state", "merged",
        "--json", "number,headRefOid",
        "--limit", "100",
    )

    matches = [
        pr for pr in prs
        if pr["headRefOid"] == commit_hash
    ]

    if len(matches) > 1:
        raise ValueError("현재 Commit에 병합된 PR을 하나로 확인할 수 없습니다.")

    return matches[0]["number"] if matches else None


# CI 검증 =====================================================================
def validate_ci(worktree, pr_number):
    checks = run_gh(
        worktree,
        "pr", "checks", str(pr_number),
        "--required",
        "--json", "name,state,bucket",
        allowed_exit_codes=(0, 1, 8),
    )

    if not checks or any(check["bucket"] != "pass" for check in checks):
        raise ValueError("CI 검증을 통과하지 못했습니다.")


# Task 완료 처리 ===============================================================
def complete_task(database, session_id, task_id, task_branch, pr_number):
    with database.transaction() as connection:
        repository = SQLiteTaskRepository(connection)
        task = repository.get_task(session_id, task_id)

        if task is None:
            raise ValueError("존재하지 않는 Task입니다.")

        if task.status != TaskStatus.IN_PROGRESS:
            raise ValueError("IN_PROGRESS 상태의 Task가 아닙니다.")

        if task.branch != task_branch:
            raise ValueError("Task Branch가 변경되었습니다.")

        if task.pr_number is not None and task.pr_number != pr_number:
            raise ValueError("등록된 PR과 병합된 PR이 일치하지 않습니다.")

        validate_pr_uniqueness(repository, session_id, task_id, pr_number)

        if task.pr_number is None:
            task.register_pr(pr_number)

        task.change_status_to_completed()
        repository.save_task(task)


# PR 중복 등록 검증 ============================================================
def validate_pr_uniqueness(repository, session_id, task_id, pr_number):
    tasks = repository.list_tasks(session_id)

    if any(
        task.id != task_id and task.pr_number == pr_number
        for task in tasks
    ):
        raise ValueError("다른 Task에 등록된 PR입니다.")


# Git 명령어 실행 ==============================================================
def run_git(worktree, *args):
    result = subprocess.run(
        ["git", *args],
        cwd=worktree,
        capture_output=True,
        text=True,
        encoding="utf-8",
        timeout=30,
        check=True,
    )

    return result.stdout.strip()


# GitHub CLI 명령어 실행 =======================================================
def run_gh(worktree, *args, allowed_exit_codes=(0,)):
    result = subprocess.run(
        ["gh", *args],
        cwd=worktree,
        capture_output=True,
        text=True,
        encoding="utf-8",
        timeout=30,
    )

    if result.returncode not in allowed_exit_codes:
        raise RuntimeError(result.stderr.strip())

    if not result.stdout.strip():
        raise RuntimeError("GitHub 조회 결과가 존재하지 않습니다.")

    return json.loads(result.stdout)