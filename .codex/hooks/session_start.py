import json
import os
import sys
from dataclasses import dataclass
from typing import Any

from harness.application.register_session_usecase import RegisterSessionUseCase
from harness.persist.database import Database

def main() -> "SessionStartOutput":
    try:
        hook_input = SessionStartInput.from_payload(json.load(sys.stdin))
        database = Database()
        database.initialize()

        if os.environ.get("CODEX_SESSION_TYPE", "planning") == "planning":
            RegisterSessionUseCase(database).execute(hook_input.session_id, title=hook_input.session_id)

        return SessionStartOutput(continue_=True)
    except Exception as exc:
        return SessionStartOutput(continue_=False, stop_reason=f"세션 등록 실패: {exc}")



# input, output============================================================================
@dataclass(frozen=True, kw_only=True)
class SessionStartInput:
    session_id: str
    cwd: str
    hook_event_name: str
    model: str
    permission_mode: str
    source: str
    transcript_path: str | None = None

    @classmethod
    def from_payload(cls, payload: dict[str, Any]) -> "SessionStartInput":
        return cls(
            session_id=payload["session_id"],
            cwd=payload["cwd"],
            hook_event_name=payload["hook_event_name"],
            model=payload["model"],
            permission_mode=payload["permission_mode"],
            source=payload["source"],
            transcript_path=payload.get("transcript_path"),
        )


@dataclass(frozen=True, kw_only=True)
class SessionStartOutput:
    continue_: bool
    stop_reason: str | None = None

    def to_payload(self) -> dict[str, bool | str]:
        payload: dict[str, bool | str] = {"continue": self.continue_}
        if self.stop_reason is not None:
            payload["stopReason"] = self.stop_reason
        return payload


if __name__ == "__main__":
    print(json.dumps(main().to_payload(), ensure_ascii=False))
