---
name: feature-development
description: 전용 Git 작업 브랜치에서 기존 도메인 규칙을 유지한 새 기능을 분석하고 TDD로 구현·검토할 때 사용한다.
agent: [Main Agent]
---

## Boundary

### Always

- 아래 Flow와 Nodes의 순서를 따른다.
- 각 Node는 Main Agent에서 지정된 Skill을 수행한다.
- Node의 Input·Output Contract는 Workflow 계약이며, Skill 내부 계약은 각 `SKILL.md`를 따른다.
- Verification Gate를 통과하지 못하면 다음 Node로 진행하지 않는다.

### Ask First

- 지침 밖 작업, 사용자 결정 또는 승인이 필요하면 이유와 함께 질문한다.

### Never

- 임의로 Flow에 명시되지 않은 작업을 수행하지 않는다.

## Flow

### 1. git-checkout `.agents/skills/git-checkout/SKILL.md`
- 사용자가 현재 브랜치 유지를 명시했고 현재 브랜치가 확인된 대상 브랜치와 같으면 [2.domain-requirement-analyze]를 바로 수행한다.
- 건너뛴 경우 현재 세션 로그의 `git-checkout.md`에 `SKIPPED`, 대상 브랜치와 건너뛴 사유를 기록한 뒤 다음 Node로 진행한다.

### 2. domain-requirement-analyze `.agents/skills/domain-requirement-analyze/SKILL.md`
- 해당 skill 수행 후 문서 변경 요구가 없을 시 [4. code-requirement-analyze]를 바로 수행한다.

### 3. docs-sync `.agents/skills/docs-sync/SKILL.md`

### 4. code-requirement-analyze `.agents/skills/code-requirement-analyze/SKILL.md`

### 5. tdd-implementation `.agents/skills/tdd-implementation/SKILL.md`

### 6. flyway `.agents/skills/flyway/SKILL.md`
- 해당 skill 수행 전 Entity 속성 변경사항이 없을 시 [7. code-review]를 바로 수행한다.

### 7. code-review `.agents/skills/code-review/SKILL.md`
- `code-review.md`의 `status`와 `nextNode`를 읽고 아래 규칙에 따라 분기한다. 재수행은 Workflow가 수행한다.
- 도메인 규칙 누락 시 [2. domain-requirement-analyze]부터 다시 수행한다.
- 아키텍처 분석 오류 시 [4. code-requirement-analyze]부터 다시 수행한다.
- 구현 오류, 테스트 검증 오류 시 [5. tdd-implementation]부터 다시 수행한다.
- 마이그레이션 오류 시 [6. flyway]부터 다시 수행한다.
- 문서 불일치 시 [3. docs-sync]부터 다시 수행한다.

### 8. git-commit `.agents/skills/git-commit/SKILL.md`
- `code-review.md`가 `PASS`이고 사용자가 명시적으로 커밋을 승인한 경우에만 실행한다.
- 커밋 승인이나 필수 검증이 없으면 이 Node에서 대기한다.
- 커밋 실패 시 [9. git-push]로 진행하지 않는다.

### 9. git-push `.agents/skills/git-push/SKILL.md`
- 사용자가 명시적으로 push를 승인한 경우에만 실행한다.
- push 승인이 없으면 이 Node에서 대기한다.

## Exit Criteria

- 완료: 기능과 검증 결과를 커밋하고, 승인된 경우 push와 원격 반영 검증까지 완료했다.
- 대기: 커밋·push 승인, 사용자 결정 또는 추가 검증이 필요하다.
- 실패: 필수 Node나 Gate를 완료하지 못했다.
- 취소: 사용자가 기능 개발을 취소했다.
