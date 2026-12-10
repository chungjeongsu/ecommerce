## 위치 및 파일명

.agents/output/{요구사항 요약(영어로)}/{yyyy-MM-dd_HH-mm-ss}-{skill명}.md

- `{요구사항 요약(영어로)}`은 영문·숫자·하이픈·밑줄로 구성한 디렉터리 이름이다.
- 파일명의 날짜와 시간은 밑줄(`_`)로 구분한다. 예: `2026-12-09_14-30-00-separate-plans.md`.
- 승인 메시지에는 작업 디렉터리 이름을 포함한다. 예: `[update-product-api TASK-001 승인]`, `[update-product-api 전체 승인]`.

## 작성 규칙

- 한국어로 작성한다.
- 사용자가 명시적으로 승인한 경우에만 승인 여부를 체크한다.
- 계획 변경 시 영향을 받는 Task의 승인을 해제한다.
- 참고 문서는 Key로 매핑하여 중복 기록하지 않는다.
- 수행 계획은 구현 내용, 방법 및 근거를 포함하여 평문으로 작성한다.
- 의존 관계와 변경 대상의 충돌 여부를 고려하여 수행 순서를 결정한다.

## 예시

```markdown
# UpdateProduct API 구현 계획

## 사용자 요청

- 상품 수정 API를 구현해 줘.

## 목적

- 판매자가 자신이 소유한 상품의 이름과 설명을 수정한다.

## 참고 문서

- DOC-001: .agents/infos/domain/product/aggregate-root.md
- DOC-002: .agents/infos/domain/product/usecase.md
- DOC-003: .agents/infos/testing/test.md

## Task 목록

| ID | 작업 | 선행 Task | 사용자 승인 |
|---|---|---|---|
| TASK-001 | 상품 수정 Domain 행위 | 없음 | [ ] |
| TASK-002 | 상품 조회 및 저장 | 없음 | [ ] |
| TASK-003 | 상품 수정 UseCase | 001, 002 | [ ] |
| TASK-004 | 상품 수정 HTTP API | 003 | [ ] |
| TASK-005 | API 통합 테스트 | 004 | [ ] |

## 수행 순서

- Phase 1: TASK-001, TASK-002 (병렬)
- Phase 2: TASK-003
- Phase 3: TASK-004
- Phase 4: TASK-005

## TASK-001. 도메인 객체 Product 정보 수정 메서드 추가

### 목적
- 상품의 도메인 불변식을 보존하며 이름과 설명을 수정할 수 있는 메서드를 Product 객체에 추가한다.

### 참고 문서
- DOC-001: 상품 정보 변경 및 도메인 불변식
- DOC-003: 도메인 테스트 규칙

### 변경 대상

#### Product.java
- 상품명과 상품 설명을 수정할 수 있도록 `update(String name, String description)` 메서드를 추가한다.
- 상품명은 공백일 수 없으며(PRD-AGG-001), 3~12자의 길이 제한을 준수해야 한다(PRD-AGG-002).
- 상품 정보 변경을 Product Aggregate Root에서 수행하도록 하여 도메인 불변식과 내부 정합성을 보장한다.

#### ProductTest.java
- 상품 정보 수정 시 도메인 불변식이 유지되는지 검증한다.
- 정상적인 입력에서는 상품 정보가 변경되어야 하며, 상품명이 공백이거나 길이 제한을 위반하면 변경을 거부해야 한다.
- 또한 수정 실패 시 기존 상품 정보가 유지되는지 검증한다.

### Commit
- feat: 상품 정보 수정 도메인 행위 구현

## TASK-002. Product 조회·저장 기능 및 Persist 테스트
...

## TASK-003. UpdateProduct UseCase, Command, Result 및 단위 테스트
...

## TASK-004. UpdateProduct Controller, Request, Response 및 단위 테스트
...

## TASK-005. UpdateProduct API 통합 테스트
...
```
