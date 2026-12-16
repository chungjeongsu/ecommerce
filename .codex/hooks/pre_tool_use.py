import json
import os
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import Any, Literal

from harness.application.get_current_plan_hash_usecase import GetCurrentPlanHashUseCase
from harness.application.start_task_usecase import StartTaskUseCase
from harness.infra.git_client import GitClient
from harness.persist.database import Database

hooks_dir = Path(__file__).resolve().parent


def main() -> "PreToolUseOutput":
    try:
        hook_input = PreToolUseInput.from_payload(json.load(sys.stdin))
        git_client = GitClient()
        repository_path = git_client.get_repository_path(hooks_dir.parent.parent)
        if git_client.get_worktree_path(hook_input.cwd) == repository_path:
            return PreToolUseOutput()

        StartTaskUseCase(Database(), git_client, GetCurrentPlanHashUseCase()).execute(
            os.environ.get("CODEX_PARENT_SESSION_ID"),
            os.environ.get("CODEX_TASK_ID"),
            os.environ.get("CODEX_TASK_BRANCH"),
            hook_input.cwd,
            repository_path,
        )
        return PreToolUseOutput()
    except Exception as exc:
        return PreToolUseOutput(decision="deny", reason=f"PreToolUse 실패: {exc}")


# input, output
@dataclass(frozen=True, kw_only=True)
class PreToolUseInput:
    cwd: str

    @classmethod
    def from_payload(cls, payload: dict[str, Any]) -> "PreToolUseInput":
        return cls(cwd=payload["cwd"])


@dataclass(frozen=True, kw_only=True)
class PreToolUseOutput:
    decision: Literal["deny"] | None = None
    reason: str | None = None

    def to_payload(self) -> dict[str, object]:
        if self.decision is None:
            return {}
        return {
            "hookSpecificOutput": {
                "hookEventName": "PreToolUse",
                "permissionDecision": self.decision,
                "permissionDecisionReason": self.reason or "",
            }
        }


if __name__ == "__main__":
    print(json.dumps(main().to_payload(), ensure_ascii=False))
