# 공통-Exception 리팩터링 구현 계획

## 작업 정보

- task_id: TASK-001
- depends_on: []
- branch_name: v1/refactor/refactor-code-convention-task-001
- worktree: .worktree/01a2c9d7-c477-77c1-9551-cf28988094ce/task-001

## 목적

ControllerAdvice가 @Validated의 ConstraintViolationException을 일반 예외로 처리하므로 현재 재고 요청의 잘못된 ID가 500이 된다.

이 Task는 해당 도메인·계층에서 실제 필요한 정리만 수행한다. 기존 기능을 사용하는 사람은 같은 입력으로 같은 정상/오류 결과를 받아야 한다. 재고의 현재 경로 분리와 검증 오류 보완은 아래에 명시한 범위를 따른다.

## 작업 범위

- 하나의 도메인·계층이 Task(PR)이고, 아래 기능 묶음이 Sub-Task(커밋)이다.
- [전체 계획](overview/README.md)의 핵심 작성 기준·동작 보존·실행 조건을 함께 적용한다.
- 아래 소스 파일과 관련 테스트만 수정한다. 테스트는 동작 검증에 필요한 변경만 하며 포맷 통일을 목적으로 전체 테스트를 재작성하지 않는다.
- 이미 명확한 메서드는 유지한다. 단순 위임 메서드·새 공통 추상화·외부 계약 변경을 추가하지 않는다.

## 참고 문서

- 문서 키와 정확한 경로는 overview/README.md에서 확인한다: ARCH, APP, HTTP, PERSIST, CONFIG, ERROR, TEST 중 해당 계층 규칙을 적용한다.

## SUB-TASK-001. 검증 오류의 400 응답 처리

### 참고 문서

- 위 문서 키의 해당 계층 규칙 및 전체 계획의 동작 보존 조건.

### 변경 대상

- `src/main/java/com/ecommerce/project/global/exception/ControllerAdvice.java`
- 아래 회귀 테스트 중 해당 기능에 대응하는 테스트. 같은 파일이 필요하면 Sub-Task 순서대로 수정한다.

### 자세한 설명

jakarta.validation.ConstraintViolationException을 HTTP 400으로 변환한다. 기존 ErrorResponse와 일반화된 요청 오류 메시지를 사용하며 다른 핸들러의 우선순위·응답은 유지한다. 공통 예외 응답 테스트를 추가해 상태·본문을 검증한다.

변경하는 코드의 매개변수 final, 의미 있는 변수·메서드 이름, 명시적 import, record 속성별 줄바꿈과 if/try 블록 배치를 일관되게 맞춘다. 기존 트랜잭션·프록시 호출·오류 우선순위와 상태 변경 순서를 보존한다.

### Commit

- `fix: 공통-Exception 검증 오류의 400 응답 처리`

## 관련 회귀 테스트

- 해당 계층 변경은 기존 모듈 통합 테스트로 검증한다. 아래 완료 조건에 명시한 동작 경계에 필요한 테스트만 추가한다.
- 추가 대상: `src/test/java/com/ecommerce/project/global/exception/ControllerAdviceTest.java` (검증 예외의 400·ErrorResponse 응답).

## 최종 검증 조건

- 위 문제의 실행 흐름·검증/변환·이름과 선언 형식이 읽기 쉽게 정리된다. 의미 없는 파일 변경이나 테스트 추가가 없다.
- 기존 공개 API·HTTP 응답·도메인 규칙·잠금 순서·트랜잭션 경계·수량/금액·시간 계산·오류 우선순위를 보존한다.
- 각 Sub-Task에 명시한 정상·실패·동시성 동작을 기존 회귀 테스트로 확인한다. 검증 예외와 새 재고 경로는 위에 명시한 실제 MVC 검증으로 확인한다.
- Implementation/Review/Publish 역할을 따르며 Review Agent는 논리 검토만 수행한다. 최종 전체 테스트·빌드와 완료 판정은 실행기를 따른다.
- 실행하지 못한 검증과 환경 제약을 보고하고, 이를 통과로 보고하지 않는다. 모든 Task의 COMPLETED 판정이 전체 완료 조건이다.
