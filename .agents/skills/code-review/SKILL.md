---
name: code-review
description: 코드 변경이나 diff를 도메인 규칙, 정확성, 회귀 위험, 아키텍처 경계와 테스트 충분성 관점에서 검토할 때 사용한다. 수정 구현에는 사용하지 않는다.
---

## Boundary

### Always

- 관련 Architecture·Domain·Testing 문서와 리뷰 대상을 확인한다.
- `git diff --name-only`와 `git status --short`로 추적·신규 변경을 모두 확인한다.
- `code-requirement-analyze.json`에 기록된 문서와 계층별 코드 예시를 기준으로 필요한 문서 본문을 읽는다.
- 발견 사항은 위치·근거·영향과 함께 제시한다.

### Ask First

- 리뷰 범위가 불명확하거나 비용·권한·수정 승인이 필요하면 질의한다.
- 리뷰 대상을 읽을 수 없거나 검증 환경이 없어 결론을 낼 수 없으면 질의한다.

### Never

- 코드·테스트·문서를 수정하거나 근거 없는 가능성을 결함으로 확정하지 않는다.
- 발견한 문제를 직접 수정하거나 다른 Skill을 직접 재수행하지 않는다.

## Input Contract

- 사용자 요구사항 파일 경로
- 리뷰 대상 diff와 변경 목적
- `domain-requirement-analyze.json` 경로
- `code-requirement-analyze.json` 경로
- 요구사항·도메인 규칙·검증 결과
- 리뷰에 필요한 실행 환경과 미검증 사항

입력 형식은 제한하지 않지만 리뷰 대상과 변경 의도를 구분할 수 있어야 한다.

## Responsibilities

- Git Diff와 untracked 파일을 통해 전체 변경 범위를 확인한다.
- [architecture](../../infos/architecture)의 frontmatter와 `code-requirement-analyze.json`이 지정한 필요한 파일의 본문까지 확인한다.
  - 입력받은 `code-requirement-analyze.json`을 읽고 위에서 확인한 문서와 대조한다.
  - 같은 계층의 비슷한 코드 예시를 탐색하고 구조를 파악한다.
  - 예시 코드와 구현을 대조한다.
  - 코드 품질과 기존 기능에 대한 영향을 분석한다.
- [domain](../../infos/domain)의 frontmatter와 `domain-requirement-analyze.json`이 지정한 필요한 도메인 파일의 본문까지 확인한다.
  - 입력받은 `domain-requirement-analyze.json`을 읽고 위에서 확인한 문서와 대조한다.
  - 테스트가 대응하는 규칙, 불변식, 행위 등을 올바르게 검증하는지 확인한다.
- [test.md](../../infos/testing/test.md)를 읽고 테스트 규칙을 확인한다.
  - Git Diff를 통해 확인한 테스트 코드가 위의 문서의 규칙을 잘 만족하는지 확인한다.
- 테스트·검증 스크립트·migration의 실행 결과와 미검증 상태를 구분한다.
- 발견한 문제의 유형에 따라 다음 Node를 지정한다.
  - 도메인 규칙 누락 → `domain-requirement-analyze`
  - 아키텍처 분석 오류 → `code-requirement-analyze`
  - 구현·테스트 검증 오류 → `tdd-implementation`
  - migration·스키마 오류 → `flyway`
  - 문서 불일치 → `docs-sync`
- 사용자 요구사항 파일과 같은 디렉터리의 `code-review.md`에 결과를 기록한다.

## Output Contract
- 사용자 요구사항 파일과 같은 디렉터리의 `code-review.md`에 결과를 저장한다.
- 결과에 `PASS`, `FAIL`, `BLOCKED` 중 하나의 상태를 기록한다.
- 발견 사항마다 유형, 심각도, 위치, 근거, 영향과 `nextNode`를 기록한다.
- 테스트·검증 스크립트·migration은 명령, 결과와 미검증 사유를 기록한다.
- `nextNode`는 Workflow가 분기할 수 있는 Skill 이름 또는 사용자 대기로 기록한다.

## Verification Gate
- [ ] 모든 요구사항과 불변식을 검증했는가?
- [ ] 아키텍처·테스트 규칙을 준수하는가?
- [ ] 테스트가 불변식을 실질적으로 검증하는가?
- [ ] 전체 테스트와 검증 스크립트의 실행 여부와 결과를 구분했는가?
- [ ] 범위 밖 변경과 기존 기능의 훼손이 없는가?
- [ ] Git diff와 untracked 변경이 요청 범위와 일치하는가?
- [ ] `code-review.md`에 상태·근거·영향·nextNode가 기록되었는가?

## Failure Policy
- 검증 실패 시 문제와 근거를 전달한다.
- 실패 원인에 해당하는 `nextNode`를 output에 기록하고 Workflow의 분기를 기다린다.
- 실행 환경이나 사용자 결정이 부족하면 `BLOCKED`로 기록하고 사용자 대기로 전달한다.
- 리뷰 과정에서 직접 코드를 수정하지 않는다.

## Exit Criteria

- 완료: 모든 Verification Gate를 충족하고 `PASS` 결과를 기록한다.
- 실패: 문제·근거·영향·`nextNode`를 기록하고 Workflow가 재수행할 수 있게 한다.
- 대기: 검증 환경 또는 사용자 결정이 없어 `BLOCKED` 결과를 기록한다.
