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
