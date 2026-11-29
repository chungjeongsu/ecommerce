---
name: skill-create
description: 프로젝트의 Skill을 새로 만들거나 기존 Skill을 수정하고, 자동 발견 가능한 구조와 지침 품질을 검증한다.
---

# Skill Create

프로젝트의 `.agents/skills/` 아래에 Codex Skill을 생성하거나 수정한다. Skill은 특정 작업의 판단 기준과 실행 절차를 제공해야 하며, 일반적인 상식이나 다른 Skill의 책임을 중복해서 담지 않는다.

## Boundary

### Always

- 대상 Skill과 생성·수정 범위를 확인한다.
- [skill-structure.md](references/skill-structure.md)와 [design-principles.md](references/design-principles.md)를 읽는다.
- 필수 규칙을 실행 규칙·검증 항목으로 매핑한다.

### Ask First

- 책임 충돌·경로·권한·기존 규칙 변경 여부가 불명확하면 질의한다.

### Never

- 관련 없는 Skill·Workflow·문서를 수정하거나 검증되지 않은 Skill을 완료로 보고하지 않는다.
- 비밀·개인 경로·환경 임시값을 넣지 않는다.

## Input Contract

- Skill 목적·범위·사용 요청 유형
- 권한·외부 변경 범위와 기존 Skill 충돌
- 미확정 사용자 결정

## Responsibilities

- 필수 문서와 reference를 읽고 핵심 규칙을 추출한다.
- `SKILL.md`를 수정하고 필수 규칙·검증·실패 처리를 연결한다.
- 원문과 결과를 대조한다.

## Output Contract

- 수정 Skill 경로와 책임
- 읽은 reference와 적용한 규칙
- 검증 결과·미검증 항목·미해결 사항

## Verification Gate

- [ ] 올바른 경로·frontmatter·이름·책임인가?
- [ ] reference와 필수 규칙을 읽고 매핑했는가?
- [ ] 계약·권한·검증·실패·종료 상태가 있는가?
- [ ] placeholder·비밀·관련 없는 내용이 없는가?

## Failure Policy

- 입력·reference·책임이 불명확하거나 규칙 매핑·검증에 실패하면 중단하고 원인을 전달한다.

## Exit Criteria

- 완료: 필수 문서·규칙 반영·검증을 완료한다.
- 대기: 사용자 결정·추가 입력·권한이 필요하다.
- 실패: 생성·수정 또는 검증을 완료할 수 없다.
