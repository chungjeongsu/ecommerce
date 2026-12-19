import json
import re
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import Any, Literal

from harness.application.approve_task_usecase import ApproveTaskUseCase
from harness.application.register_plan_usecase import RegisterPlanUseCase
from harness.application.start_implementation_usecase import StartImplementationUseCase
from harness.persist.database import Database


def main() -> "UserPromptSubmitOutput":
    try:
        hook_input = UserPromptSubmitInput.from_payload(json.load(sys.stdin))
        match = re.fullmatch(r"\[(TASK-[0-9]{3}|전체) 승인\]", hook_input.prompt)

        if match:
            process_task_approval(hook_input, match.group(1))

        return UserPromptSubmitOutput()
    except Exception as exc:
        return UserPromptSubmitOutput(decision="block", reason=f"UserPromptSubmit 실패: {exc}")


def process_task_approval(hook_input: "UserPromptSubmitInput", approve_type: str) -> None:
    database = Database()
    database.initialize()
    output_path = Path(__file__).resolve().parents[2] / ".agents" / "output"

    RegisterPlanUseCase(database).execute(hook_input.session_id, output_path)

    if approve_type == "전체": # 만일 전체 승인이라면 구현 시작 유즈케이스
        StartImplementationUseCase(database).execute(hook_input.session_id, output_path)
        return

    if re.fullmatch(r"TASK-[0-9]{3}", approve_type): # 만일 TASK~ 승인 이라면 개별 승인 유즈케이스
        ApproveTaskUseCase(database).execute(hook_input.session_id, approve_type, output_path)
        return


# input, output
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


@dataclass(frozen=True, kw_only=True)
class UserPromptSubmitOutput:
    decision: Literal["block"] | None = None
    reason: str | None = None

    def to_payload(self) -> dict[str, str]:
        if self.decision is None:
            return {}
        return {"decision": self.decision, "reason": self.reason or ""}


if __name__ == "__main__":
    print(json.dumps(main().to_payload(), ensure_ascii=False))
