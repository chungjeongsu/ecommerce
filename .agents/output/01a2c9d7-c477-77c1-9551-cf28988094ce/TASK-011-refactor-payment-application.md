# 결제-Application 리팩터링 구현 계획

## 작업 정보

- task_id: TASK-011
- depends_on: [TASK-007, TASK-009]
- branch_name: v1/refactor/refactor-code-convention-task-011
- worktree: .worktree/01a2c9d7-c477-77c1-9551-cf28988094ce/task-011

## 목적

승인 Impl의 복합 조건과 switch, Facade의 try/catch·결과 반영이 압축되어 있으며 변수명이 impl/p/all 등으로 역할을 숨긴다.

이 Task는 해당 도메인·계층에서 실제 필요한 정리만 수행한다. 기존 기능을 사용하는 사람은 같은 입력으로 같은 정상/오류 결과를 받아야 한다. 재고의 현재 경로 분리와 검증 오류 보완은 아래에 명시한 범위를 따른다.

## 작업 범위

- 하나의 도메인·계층이 Task(PR)이고, 아래 기능 묶음이 Sub-Task(커밋)이다.
- [전체 계획](overview/README.md)의 핵심 작성 기준·동작 보존·실행 조건을 함께 적용한다.
- 아래 소스 파일과 관련 테스트만 수정한다. 테스트는 동작 검증에 필요한 변경만 하며 포맷 통일을 목적으로 전체 테스트를 재작성하지 않는다.
- 이미 명확한 메서드는 유지한다. 단순 위임 메서드·새 공통 추상화·외부 계약 변경을 추가하지 않는다.

## 참고 문서

- 문서 키와 정확한 경로는 overview/README.md에서 확인한다: ARCH, APP, HTTP, PERSIST, CONFIG, ERROR, TEST 중 해당 계층 규칙을 적용한다.
- 도메인 진입점: `.agents/infos/domain/payment.md`. 이 문서가 가리키는 aggregate-root·internal-object·usecase 규칙을 따른다.

## SUB-TASK-001. 생성·재시도·주문 종료 보호

### 참고 문서

- 위 문서 키의 해당 계층 규칙 및 전체 계획의 동작 보존 조건.

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/CreatePaymentUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/PrepareOrderTerminationApiImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/RetryPaymentUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/result/CreatePaymentResult.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/result/RetryPaymentResult.java`
- 아래 회귀 테스트 중 해당 기능에 대응하는 테스트. 같은 파일이 필요하면 Sub-Task 순서대로 수정한다.

### 자세한 설명

구매자·주문·금액·전체 결제 이력 확인과 새 결제 생성/종료 차단 판별을 구분한다. 새 멱등키·기존 이력·오류 계약·Order→Payment 잠금을 유지한다.

변경하는 코드의 매개변수 final, 의미 있는 변수·메서드 이름, 명시적 import, record 속성별 줄바꿈과 if/try 블록 배치를 일관되게 맞춘다. 기존 트랜잭션·프록시 호출·오류 우선순위와 상태 변경 순서를 보존한다.

### Commit

- `refactor: 결제-Application 생성·재시도·주문 종료 보호`

## SUB-TASK-002. 승인 시작·PG 호출·결과 반영

### 참고 문서

- 위 문서 키의 해당 계층 규칙 및 전체 계획의 동작 보존 조건.

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseFacade.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/result/ApprovePaymentResult.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/result/PaymentProcessingResult.java`
- 아래 회귀 테스트 중 해당 기능에 대응하는 테스트. 같은 파일이 필요하면 Sub-Task 순서대로 수정한다.

### 자세한 설명

Facade의 외부 호출과 Impl의 검증·상태별 반영을 의미 있는 단계로 나눈다. PG 호출 중 트랜잭션 미유지, 최종 결과 멱등성·UNKNOWN·후속 롤백·FailureStage와 필수 오류 로그를 보존한다.

변경하는 코드의 매개변수 final, 의미 있는 변수·메서드 이름, 명시적 import, record 속성별 줄바꿈과 if/try 블록 배치를 일관되게 맞춘다. 기존 트랜잭션·프록시 호출·오류 우선순위와 상태 변경 순서를 보존한다.

### Commit

- `refactor: 결제-Application 승인 시작·PG 호출·결과 반영`

## SUB-TASK-003. 복구·만료·후보 조회

### 참고 문서

- 위 문서 키의 해당 계층 규칙 및 전체 계획의 동작 보존 조건.

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/ExpirePaymentUseCaseFacade.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/ExpirePaymentUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/FindExpirationCandidatesUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/FindRecoveryCandidatesUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/RecoverPaymentUseCaseFacade.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/RecoverPaymentUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/result/ExpirePaymentResult.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/result/FindExpirationCandidatesResult.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/result/FindRecoveryCandidatesResult.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/result/RecoverPaymentResult.java`
- 아래 회귀 테스트 중 해당 기능에 대응하는 테스트. 같은 파일이 필요하면 Sub-Task 순서대로 수정한다.

### 자세한 설명

PG 결과 조회/동일 멱등키 재승인/로컬 결과 재반영과 READY 자체 만료를 구분한다. 후보 커서·기준 시각, 독립 만료 기한과 불명확한 PG 결과의 상태 유지, public 프록시 트랜잭션 경계를 유지한다.

변경하는 코드의 매개변수 final, 의미 있는 변수·메서드 이름, 명시적 import, record 속성별 줄바꿈과 if/try 블록 배치를 일관되게 맞춘다. 기존 트랜잭션·프록시 호출·오류 우선순위와 상태 변경 순서를 보존한다.

### Commit

- `refactor: 결제-Application 복구·만료·후보 조회`

## 관련 회귀 테스트

- `src/test/java/com/ecommerce/project/payment/ApprovePaymentIntegrationTest.java`
- `src/test/java/com/ecommerce/project/payment/CreatePaymentIntegrationTest.java`
- `src/test/java/com/ecommerce/project/payment/ExpirePaymentIntegrationTest.java`
- `src/test/java/com/ecommerce/project/payment/PrepareOrderTerminationApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/payment/RecoverPaymentIntegrationTest.java`
- `src/test/java/com/ecommerce/project/payment/RetryPaymentIntegrationTest.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/ApprovePaymentImplTest.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/CreatePaymentUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/ExpirePaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/PrepareOrderTerminationApiImplTest.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/RecoverPaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/RecoverPaymentValidationTest.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/RetryPaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/RetryPaymentValidationTest.java`

## 최종 검증 조건

- 위 문제의 실행 흐름·검증/변환·이름과 선언 형식이 읽기 쉽게 정리된다. 의미 없는 파일 변경이나 테스트 추가가 없다.
- 기존 공개 API·HTTP 응답·도메인 규칙·잠금 순서·트랜잭션 경계·수량/금액·시간 계산·오류 우선순위를 보존한다.
- 각 Sub-Task에 명시한 정상·실패·동시성 동작을 기존 회귀 테스트로 확인한다. 검증 예외와 새 재고 경로는 위에 명시한 실제 MVC 검증으로 확인한다.
- Implementation/Review/Publish 역할을 따르며 Review Agent는 논리 검토만 수행한다. 최종 전체 테스트·빌드와 완료 판정은 실행기를 따른다.
- 실행하지 못한 검증과 환경 제약을 보고하고, 이를 통과로 보고하지 않는다. 모든 Task의 COMPLETED 판정이 전체 완료 조건이다.
