import json
import subprocess
from pathlib import Path


class GitClient:
    def get_current_branch(self, cwd):
        return self._run(cwd, "symbolic-ref", "--short", "HEAD")

    def get_head_commit(self, cwd):
        return self._run(cwd, "rev-parse", "HEAD")

    def get_worktree_path(self, cwd):
        return Path(self._run(cwd, "rev-parse", "--show-toplevel")).resolve()

    def get_repository_path(self, cwd):
        git_dir = Path(self._run(cwd, "rev-parse", "--git-common-dir"))
        if not git_dir.is_absolute():
            git_dir = Path(cwd) / git_dir
        return git_dir.resolve().parent

    def is_same_repository(self, cwd, repository_path):
        return self.get_repository_path(cwd) == Path(repository_path).resolve()

    def _run(self, cwd, *args):
        result = subprocess.run(
            ["git", "-C", str(cwd), *args],
            capture_output=True,
            text=True,
            check=True,
        )
        return result.stdout.strip()


class GitHubClient:
    def __init__(self, repository):
        self._repository = repository

    @staticmethod
    def get_repository_info(cwd):
        result = subprocess.run(
            ["gh", "repo", "view", "--json", "nameWithOwner,defaultBranchRef"],
            cwd=cwd,
            capture_output=True,
            text=True,
            encoding="utf-8",
            timeout=30,
            check=True,
        )
        return json.loads(result.stdout)

    def get_pr(self, pr_number):
        return self._execute([
            "pr", "view", str(pr_number),
            "--json", "number,state,headRefName,baseRefName,headRefOid,mergeCommit"
        ])

    def find_merged_pr_if_any(self, branch, commit_hash):
        prs = self._execute([
            "pr", "list", "--head", branch, "--state", "merged",
            "--json", "number,headRefOid", "--limit", "100"
        ])
        matches = [pr for pr in prs if pr["headRefOid"] == commit_hash]
        if len(matches) > 1:
            raise ValueError("현재 Commit에 병합된 PR을 하나로 확인할 수 없습니다.")
        return matches[0]["number"] if matches else None

    def get_ci_checks(self, pr_number):
        return self._execute([
            "pr", "checks", str(pr_number),
            "--required",
            "--json", "name,state,bucket"
        ], allowed_exit_codes=(0, 1, 8))

    def is_ci_passed(self, pr_number):
        checks = self.get_ci_checks(pr_number)

        return bool(checks) and all(
            check["bucket"] == "pass"
            for check in checks
        )

    # 외부 명령어 실행=======================================

    def _execute(self, args, allowed_exit_codes=(0,)):
        result = subprocess.run(
            ["gh", *args, "--repo", self._repository],
            capture_output=True,
            text=True,
            encoding="utf-8",
            timeout=30
        )
        self._ensure_success(result, allowed_exit_codes)
        return json.loads(result.stdout)

    # 행동 계약=============================================

    def _ensure_success(self, result, allowed_exit_codes):
        if result.returncode not in allowed_exit_codes:
            raise RuntimeError(result.stderr.strip())

        if not result.stdout.strip():
            raise RuntimeError(result.stderr.strip() or "GitHub 조회 결과가 존재하지 않습니다.")
