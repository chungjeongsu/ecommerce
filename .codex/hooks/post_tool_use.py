import json
import os
import re
import sys
from dataclasses import dataclass
from typing import Any, Literal

from harness.application.complete_task_usecase import CompleteTaskUseCase
from harness.application.register_pr_usecase import RegisterPrUseCase
from harness.persist.database import Database


def main() -> "PostToolUseOutput":
    try:
        hook_input = PostToolUseInput.from_payload(json.load(sys.stdin))
        if hook_input.tool_name != "Bash" or not isinstance(hook_input.tool_input, dict):
            return PostToolUseOutput()

        command = hook_input.tool_input.get("command", "")
        if not isinstance(command, str):
            return PostToolUseOutput()

        session_id = os.environ.get("CODEX_PARENT_SESSION_ID")
        parent_branch = os.environ.get("CODEX_PARENT_BRANCH")
        task_id = os.environ.get("CODEX_TASK_ID")
        if re.search(r"\bgh\s+pr\s+create\b", command):
            RegisterPrUseCase(Database()).execute(session_id, task_id, hook_input.cwd)

        if re.search(r"\bgh\s+pr\s+merge\b", command):
            CompleteTaskUseCase(Database()).execute(session_id, task_id, hook_input.cwd, parent_branch)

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
