import json
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import Any, Literal


# 경로 설정 ==================================================================
HOOKS_PATH = Path(__file__).resolve().parent

sys.path.insert(0, str(HOOKS_PATH))

from user_prompt_submit.handler import handle_user_prompt_submit


# Hook 진입점 ================================================================
def main() -> "UserPromptSubmitOutput":
    try:
        hook_input = UserPromptSubmitInput.from_payload(json.load(sys.stdin))

        handle_user_prompt_submit(hook_input)

        return UserPromptSubmitOutput()

    except Exception as exc:
        return UserPromptSubmitOutput(
            decision="block",
            reason=f"UserPromptSubmit 실패: {exc}",
        )


# Input ======================================================================
@dataclass(frozen=True, kw_only=True)
class UserPromptSubmitInput:
    session_id: str
    cwd: str
    hook_event_name: str
    model: str
    permission_mode: str
    turn_id: str
    prompt: str
    transcript_path: str | None = None

    @classmethod
    def from_payload(cls, payload: dict[str, Any]) -> "UserPromptSubmitInput":
        return cls(
            session_id=payload["session_id"],
            cwd=payload["cwd"],
            hook_event_name=payload["hook_event_name"],
            model=payload["model"],
            permission_mode=payload["permission_mode"],
            turn_id=payload["turn_id"],
            prompt=payload["prompt"],
            transcript_path=payload.get("transcript_path"),
        )


# Output =====================================================================
@dataclass(frozen=True, kw_only=True)
class UserPromptSubmitOutput:
    decision: Literal["block"] | None = None
    reason: str | None = None

    def to_payload(self) -> dict[str, str]:
        if self.decision is None:
            return {}

        return {
            "decision": self.decision,
            "reason": self.reason or "",
        }


if __name__ == "__main__":
    print(json.dumps(main().to_payload(), ensure_ascii=False))