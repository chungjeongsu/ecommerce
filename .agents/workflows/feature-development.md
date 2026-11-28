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

- agent: Main Agent에서 실행.
- Input Contract
  - 사용자의 자연어 명령
- Output Contract
  - `.agents/log/{세션ID}-git-checkout.md`로 저장한다.
  - 브랜치명, 기준 커밋과 스크립트 실행 결과를 기록한다.
- Conditional Node
  - 브랜치명·작업 트리·충돌·동기화가 불명확하면 질문하거나 중단한다.
- Verification Gate
  - [ ] Output 파일이 저장되었는가?
  - [ ] 브랜치가 확인되고 `main`이 동기화되었는가?

### 2. domain-requirement-analyze `.agents/skills/domain-requirement-analyze/SKILL.md`

- agent: Main Agent에서 실행.
- Input Contract
  - 사용자의 자연어 명령
  - 이전 Output: `.agents/log/{세션ID}-git-checkout.md`
- Output Contract
  - `.agents/log/{세션ID}-domain-requirement-analyze.md`로 저장한다.
  - 적용 규칙, 근거 문서, 미결정 사항과 규칙 변경 여부를 기록한다.
- Conditional Node
  - 이전 Output이 없거나 요구사항이 모호하면 질문하고 중단한다.
  - 도메인 규칙 변경이면 `domain-change` Workflow로 전환한다.
- Verification Gate
  - [ ] Output 파일이 저장되었는가?
  - [ ] 규칙과 판단 근거가 확인되는가?

### 3. docs-sync `.agents/skills/docs-sync/SKILL.md`

- agent: Main Agent에서 실행.
- Input Contract
  - 사용자의 자연어 명령
  - 이전 Output: `.agents/log/{세션ID}-domain-requirement-analyze.md`
- Output Contract
  - `.agents/log/{세션ID}-docs-sync.md`로 저장한다.
  - 변경 문서, 변경 근거와 문서 일관성 결과를 기록한다.
- Conditional Node
  - 확정된 규칙 변경이 없으면 실행하지 않고 건너뜀 결과를 기록한다.
  - 문서 충돌이나 소유권 불명확 시 질문하고 중단한다.
- Verification Gate
  - [ ] Output 파일이 저장되었는가?
  - [ ] 확정된 내용만 문서에 반영되었는가?

### 4. code-requirement-analyze `.agents/skills/code-requirement-analyze/SKILL.md`

- agent: Main Agent에서 실행.
- Input Contract
  - 사용자의 자연어 명령
  - 이전 Output: `.agents/log/{세션ID}-domain-requirement-analyze.md`, `.agents/log/{세션ID}-docs-sync.md`
- Output Contract
  - `.agents/log/{세션ID}-code-requirement-analyze.md`로 저장한다.
  - 변경 후보, 책임 매핑, 테스트·스키마·인프라 영향을 기록한다.
- Conditional Node
  - 이전 분석 결과가 없거나 범위·공개 계약이 불명확하면 질문하고 중단한다.
  - 구조 개선은 `refactoring` Workflow로 전환한다.
- Verification Gate
  - [ ] Output 파일이 저장되었는가?
  - [ ] 요구사항과 변경·검증 책임이 연결되었는가?

### 5. tdd-implementation `.agents/skills/tdd-implementation/SKILL.md`

- agent: Main Agent에서 실행.
- Input Contract
  - 사용자의 자연어 명령
  - 이전 Output: `.agents/log/{세션ID}-domain-requirement-analyze.md`, `.agents/log/{세션ID}-code-requirement-analyze.md`
- Output Contract
  - `.agents/log/{세션ID}-tdd-implementation.md`로 저장한다.
  - 변경 코드·테스트 경로, 실행 결과와 잔여 위험을 기록한다.
- Conditional Node
  - 이전 분석 결과가 없거나 규칙이 미확정이면 중단한다.
  - Repository 변경은 DB 통합 테스트를 추가한다.
  - Entity·스키마 변경은 `flyway`로 이동한다.
- Verification Gate
  - [ ] Output 파일이 저장되었는가?
  - [ ] 실패 테스트부터 구현·통과까지 확인되는가?

### 6. flyway `.agents/skills/flyway/SKILL.md`

- agent: Main Agent에서 실행.
- Input Contract
  - 사용자의 자연어 명령
  - 이전 Output: `.agents/log/{세션ID}-code-requirement-analyze.md`, `.agents/log/{세션ID}-tdd-implementation.md`
- Output Contract
  - `.agents/log/{세션ID}-flyway.md`로 저장한다.
  - 마이그레이션 판단·파일, validation·통합 테스트 결과를 기록한다.
- Conditional Node
  - Entity·스키마 변경이 없으면 실행하지 않고 건너뜀 결과를 기록한다.
  - 삭제·backfill·외래키 등 위험 변경은 질문하고 중단한다.
- Verification Gate
  - [ ] Output 파일이 저장되었는가?
  - [ ] Entity·SQL·실제 스키마 일치가 확인되는가?

### 7. code-review `.agents/skills/code-review/SKILL.md`

- agent: Main Agent에서 실행.
- Input Contract
  - 사용자의 자연어 명령
  - 이전 Output: `.agents/log/{세션ID}-tdd-implementation.md`, `.agents/log/{세션ID}-flyway.md`
  - 현재 전체 diff
- Output Contract
  - `.agents/log/{세션ID}-code-review.md`로 저장한다.
  - 발견 사항, 근거·영향·수정 조건과 리뷰 상태를 기록한다.
- Conditional Node
  - 차단 사항이 있으면 책임 Node 수정 후 재검토한다.
  - 통과 전에는 `git-commit`으로 이동하지 않는다.
- Verification Gate
  - [ ] Output 파일이 저장되었는가?
  - [ ] 발견 사항에 위치·근거·영향이 있는가?

### 8. git-commit `.agents/skills/git-commit/SKILL.md`

- agent: Main Agent에서 실행.
- Input Contract
  - 사용자의 자연어 명령
  - 이전 Output: `.agents/log/{세션ID}-code-review.md`
  - 현재 전체 diff와 검증 결과
- Output Contract
  - `.agents/log/{세션ID}-git-commit.md`로 저장한다.
  - 커밋 ID·메시지·파일, 전후 상태와 검증 결과를 기록한다.
- Conditional Node
  - 리뷰 차단·범위 불일치·검증 누락이 있으면 커밋하지 않는다.
- Verification Gate
  - [ ] Output 파일이 저장되었는가?
  - [ ] staged diff·메시지·커밋 후 상태가 요청과 일치하는가?

### 9. git-push `.agents/skills/git-push/SKILL.md`

- agent: Main Agent에서 실행.
- Input Contract
  - 사용자의 자연어 명령과 push 승인
  - 이전 Output: `.agents/log/{세션ID}-git-commit.md`
  - 브랜치·원격·전체 diff와 검증 결과
- Output Contract
  - `.agents/log/{세션ID}-git-push.md`로 저장한다.
  - Push 요약, 원격 반영 결과와 미해결 사항을 기록한다.
- Conditional Node
  - 승인·검증·대상이 불명확하거나 작업 트리가 dirty하면 실행하지 않는다.
- Verification Gate
  - [ ] Output 파일이 저장되었는가?
  - [ ] push 후 로컬·원격 HEAD가 일치하는가?

## Exit Criteria

- 완료: 기능과 검증 결과를 커밋했다.
- 대기: 사용자 결정, 승인 또는 추가 검증이 필요하다.
- 실패: 필수 Node나 Gate를 완료하지 못했다.
- 취소: 사용자가 기능 개발을 취소했다.
