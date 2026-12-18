import json
import os
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import Any, Literal

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / ".agents" / "skills" / "github"))

from git_client import GitClient
from github_client import GitHubClient
from harness.application.complete_task_usecase import CompleteTaskUseCase
from harness.domain.task import TaskStatus
from harness.persist.database import Database
from harness.persist.sqlite_session_repository import SQLiteSessionRepository


def main() -> "PostToolUseOutput":
    try:
        hook_input = PostToolUseInput.from_payload(json.load(sys.stdin))
        if os.environ.get("CODEX_SESSION_TYPE") != "git":
            return PostToolUseOutput()

        session_id = os.environ.get("CODEX_PARENT_SESSION_ID")
        parent_branch = os.environ.get("CODEX_PARENT_BRANCH")
        task_id = os.environ.get("CODEX_TASK_ID")
        worktree = str(Path(hook_input.cwd) / ".worktree" / task_id)
        database = Database()
        with database.transaction() as connection:
            session = SQLiteSessionRepository(connection).find_by_id(session_id)
            if session is None:
                raise ValueError("존재하지 않는 Session입니다.")
            task = next((task for task in session.tasks if task.id == task_id), None)
            if task is None:
                raise ValueError("존재하지 않는 Task입니다.")
            if task.status == TaskStatus.COMPLETED or not task.branch:
                return PostToolUseOutput()
            task_branch = task.branch
            pr_number = task.pr_number

        git = GitClient()
        commit_hash = git.get_head_commit(worktree)
        repository_name = GitHubClient.get_repository_info(worktree)["nameWithOwner"]
        merged_pr_number = GitHubClient(repository_name).find_merged_pr_if_any(task_branch, commit_hash)
        if merged_pr_number is None:
            return PostToolUseOutput()
        if pr_number is not None and pr_number != merged_pr_number:
            raise ValueError("등록된 PR과 병합된 PR이 일치하지 않습니다.")
        CompleteTaskUseCase(database).execute(session_id, task_id, worktree, parent_branch, merged_pr_number)

        return PostToolUseOutput()
    except Exception as exc:
        return PostToolUseOutput(decision="block", reason=f"PostToolUse 실패: {exc}")


# input, output
@dataclass(frozen=True, kw_only=True)
class PostToolUseInput:
    session_id: str
    cwd: str
    hook_event_name: str
    model: str
    permission_mode: str
    turn_id: str
    tool_use_id: str
    tool_name: str
    tool_input: Any
    tool_response: Any
    transcript_path: str | None = None

    @classmethod
    def from_payload(cls, payload: dict[str, Any]) -> "PostToolUseInput":
        return cls(
            session_id=payload["session_id"],
            cwd=payload["cwd"],
            hook_event_name=payload["hook_event_name"],
            model=payload["model"],
            permission_mode=payload["permission_mode"],
            turn_id=payload["turn_id"],
            tool_use_id=payload["tool_use_id"],
            tool_name=payload["tool_name"],
            tool_input=payload["tool_input"],
            tool_response=payload["tool_response"],
            transcript_path=payload.get("transcript_path"),
        )


@dataclass(frozen=True, kw_only=True)
class PostToolUseOutput:
    decision: Literal["block"] | None = None
    reason: str | None = None

    def to_payload(self) -> dict[str, str]:
        if self.decision is None:
            return {}
        return {"decision": self.decision, "reason": self.reason or ""}


if __name__ == "__main__":
    print(json.dumps(main().to_payload(), ensure_ascii=False))
