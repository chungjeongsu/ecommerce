import re
import hashlib
from dataclasses import dataclass


@dataclass(frozen=True)
class TaskPlan:
    task_id: str
    task_name: str
    title: str
    dependencies: tuple[str, ...]
    plan_hash: str

    @classmethod
    def parse(cls, filename, content: bytes):
        text = content.decode("utf-8")
        text = text.replace("\r\n", "\n")

        file_task_id, task_name = cls._validate_filename(filename)

        title = cls._validate_title(text)
        task_id = cls._validate_task_id(text)
        dependencies = cls._validate_dependencies(text)
        cls._ensure_task_id_matches(file_task_id, task_id)

        return cls(
            task_id=task_id,
            task_name=task_name,
            title=title,
            dependencies=dependencies,
            plan_hash=hashlib.sha256(content).hexdigest()
        )


    # 값 검증===============================================

    @classmethod
    def _validate_filename(cls, filename):
        match = re.fullmatch(
            r"(TASK-[0-9]{3})-([a-z0-9]+(?:-[a-z0-9]+)*)\.md",
            filename
        )

        if match is None:
            raise ValueError("잘못된 Task 파일명입니다.")

        return match.group(1), match.group(2)

    @classmethod
    def _validate_title(cls, text):
        match = re.match(
            r"^# (.+) 구현 계획[ \t]*$",
            text,
            re.MULTILINE
        )

        if match is None:
            raise ValueError("Task 제목이 존재하지 않습니다.")

        return match.group(1).strip()

    @classmethod
    def _validate_task_id(cls, text):
        task_id = cls._validate_field(text, "task_id")

        if not re.fullmatch(r"TASK-[0-9]{3}", task_id):
            raise ValueError("잘못된 Task ID입니다.")

        return task_id

    @classmethod
    def _validate_dependencies(cls, text):
        value = cls._validate_field(text, "depends_on")

        if not re.fullmatch(
            r"\[\s*(?:TASK-[0-9]{3}(?:\s*,\s*TASK-[0-9]{3})*)?\s*\]",
            value
        ):
            raise ValueError("잘못된 depends_on 형식입니다.")

        return tuple(re.findall(r"TASK-[0-9]{3}", value))

    @classmethod
    def _validate_field(cls, text, field):
        sections = re.findall(
            r"^## 작업 정보[ \t]*\n(.*?)(?=^## |\Z)",
            text,
            re.MULTILINE | re.DOTALL
        )

        if len(sections) != 1:
            raise ValueError("작업 정보는 하나만 존재해야 합니다.")

        matches = re.findall(
            rf"^- {field}:[ \t]*(.*)$",
            sections[0],
            re.MULTILINE
        )

        if len(matches) != 1:
            raise ValueError(f"잘못된 {field} 필드입니다.")

        return matches[0].strip()

    @classmethod
    def _ensure_task_id_matches(cls, file_task_id, task_id):
        if file_task_id != task_id:
            raise ValueError("파일명과 문서의 Task ID가 일치하지 않습니다.")