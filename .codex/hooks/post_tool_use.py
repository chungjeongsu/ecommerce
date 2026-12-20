import json
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import Any, Literal


# 모듈 탐색 경로 설정 ==========================================================
HOOKS_PATH = Path(__file__).resolve().parent
sys.path.insert(0, str(HOOKS_PATH))
from post_tool_use.handler import handle_post_tool_use


# 메인 로직 ===================================================================
def main() -> "PostToolUseOutput":
    try:
        hook_input = PostToolUseInput.from_payload(json.load(sys.stdin))

        handle_post_tool_use(hook_input)

        return PostToolUseOutput()
    except Exception as exc:
        return PostToolUseOutput(decision="block", reason=f"PostToolUse 실패: {exc}")


# Hook Input =================================================================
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


# Hook Output ================================================================
@dataclass(frozen=True, kw_only=True)
class PostToolUseOutput:
    decision: Literal["block"] | None = None
    reason: str | None = None

    def to_payload(self) -> dict[str, str]:
        if self.decision is None:
            return {}

        return {
            "decision": self.decision,
            "reason": self.reason or "",
        }


# 진입점 =====================================================================
if __name__ == "__main__":
    print(json.dumps(main().to_payload(), ensure_ascii=False))