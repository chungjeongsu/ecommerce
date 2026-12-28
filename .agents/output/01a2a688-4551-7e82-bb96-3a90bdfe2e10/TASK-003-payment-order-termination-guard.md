# 주문 종료 결제 보호 API 구현 계획

## 작업 정보

- task_id: TASK-003
- depends_on: []
- branch_name: v1/feat/order-api-task-003
- worktree: .worktree/01a2a688-4551-7e82-bb96-3a90bdfe2e10/task-003

## 목적

PrepareOrderTerminationApi 하나로 주문 취소·만료 전 결제 상태를 보호한다.

## 작업 범위

결제 이력 전체 조회와 종료 허용 판단, 주문 기한에 따른 READY 결제의 로컬 만료를 담당한다. 주문 기한이 만료의 기준이며 READY 결제의 개별 기한이 아직 남아 있어도 주문 만료를 보류하지 않는다. PG 승인·조회·Webhook 구현은 포함하지 않는다.

## 참고 문서

- D: `.agents/infos/domain/order/usecase.md` (ORD-UC-019,022), `.agents/infos/domain/payment/aggregate-root.md`, `.agents/infos/domain/payment/internal-object.md`, `.agents/infos/domain/payment/usecase.md` (PAY-UC-037~039,054,059~061)
- A: `.agents/infos/architecture/module/spring-modulith.md`, `.agents/infos/architecture/convention/api/api.md`, `.agents/infos/architecture/convention/application/ApiImpl.md`, `.agents/infos/architecture/convention/persist/persist.md`
- T: `.agents/infos/testing/test.md`
- BASE: `MAIN/payment/internal/domain/Payment.java`, `MAIN/payment/internal/persist/PaymentRepository.java`

## 구현 전 확인 사항

도메인 문서는 사용자가 직접 수정한다. PaymentStatus의 READY 전이 규칙에 주문 만료에 따른 EXPIRED 전이를 명시하고, 결제 자체 만료와 주문 만료의 기준을 구분한 내용을 구현 전에 확인한다. 구현 Agent는 `.agents/infos/domain`을 읽기 전용 참고 자료로 사용하며 수정하지 않는다. 문서와 계획에 불일치가 남으면 사용자에게 보고한다.

## 의존 관계 및 충돌 관리

User/Order 변경 파일이 없어 TASK-001·002와 독립적으로 수행할 수 있다. TASK-004·005가 이 API를 사용한다.

## SUB-TASK-001. API 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/api/PrepareOrderTerminationApi.java`
- `src/main/java/com/ecommerce/project/payment/api/request/PrepareOrderTerminationReq.java`
- `src/main/java/com/ecommerce/project/payment/api/response/PrepareOrderTerminationRes.java`

### 자세한 설명

요청 orderId/목적(CANCEL 또는 EXPIRE)/currentTime/orderExpiresAt, 응답 허용 여부/공개 차단 사유를 정의한다. 시각 값은 필수이며 orderExpiresAt은 호출자가 잠근 주문에서 가져온 만료 시각이다. EXPIRE는 currentTime >= orderExpiresAt인 경우에만 실행한다. CANCEL은 주문 기한 도달 여부를 제한하지 않는다.
호출자는 먼저 주문을 잠근 트랜잭션에서 호출해야 한다. 
PaymentStatus 등 내부 타입을 노출하지 않는다.

### Commit

- `feat: 주문 종료 결제 보호 공개 계약 추가`

## SUB-TASK-002. Persist 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/persist/PaymentRepository.java`
- `src/test/java/com/ecommerce/project/payment/internal/persist/PaymentRepositoryTest.java`

### 자세한 설명

orderId에 속한 모든 결제를 ID 오름차순 비관적 쓰기 잠금으로 조회한다. 
최신 한 건만 검사하지 않는다. 
기존 idx_payment_order_status를 활용하며 MySQL 저장소 테스트로 누락 없는 복수 이력 조회와 행 잠금을 검증한다.

### Commit

- `feat: 주문 결제 이력 잠금 조회 추가`

## SUB-TASK-003. Domain 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/domain/Payment.java`
- `src/test/java/com/ecommerce/project/payment/internal/domain/PaymentTest.java`

### 자세한 설명

사용자가 정리한 도메인 문서를 기준으로 결제 자체 기한에 따른 기존 READY → EXPIRED 전이는 유지하고, 주문 기한 도달에 따른 READY → EXPIRED 전이를 구현한다. 구현 Agent는 도메인 문서를 수정하지 않는다. 주문 만료는 주문의 기한을 기준으로 판단하며 Payment의 개별 expiresAt을 추가 조건으로 요구하지 않는다. IN_PROGRESS/UNKNOWN의 결과 확인과 DONE의 성공 반영은 일반 주문 만료와 구분한다.

기존 Payment.expire(currentTime)는 자신의 결제 기한을 검사하므로 변경하지 않는다. 주문 만료 전용 행위 expireByOrderExpiration(currentTime, orderExpiresAt)을 추가한다. READY인지, 전달된 두 시각이 유효하며 currentTime >= orderExpiresAt인지 검증한 뒤 EXPIRED로 전이한다. 자신의 expiresAt은 이 행위의 만료 조건으로 검사하지 않고 저장된 기한 값도 변경하지 않는다. Order Entity나 Repository를 Domain에 전달하지 않는다. 여러 Payment 이력 중 차단 상태가 있는지 판단하는 책임은 Application에 둔다.

실패하는 도메인 테스트부터 작성한다. 주문 기한 전에는 거절하고 정각·후에는 허용하는지, Payment.expiresAt이 현재보다 미래여도 READY는 주문 기한에 따라 만료되는지 검증한다. READY 외 상태에서 이 행위를 호출하면 상태가 바뀌지 않아야 한다. 기존 결제 자체 만료와 PG 확인에 따른 만료 행위의 테스트도 유지한다. 필드·스키마 변경은 없다.

### Commit

- `feat: 주문 기한에 따른 준비 결제 만료 행위 추가`

## SUB-TASK-004. Application 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/PrepareOrderTerminationApiImpl.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/PrepareOrderTerminationApiImplTest.java`
- `src/test/java/com/ecommerce/project/payment/PrepareOrderTerminationApiIntegrationTest.java`

### 자세한 설명

요청은 orderId, 목적(CANCEL/EXPIRE), Application에서 전달받은 currentTime과 잠근 주문의 orderExpiresAt이다. 
응답은 종료 허용 여부와 외부 공개용 차단 사유이며 내부 PaymentStatus를 노출하지 않는다. 
계약은 호출자가 주문 Root를 먼저 잠근 트랜잭션 안에서 사용한다는 전제를 명시한다. 
MANDATORY 전파로 트랜잭션 없는 호출을 막고 해당 orderId의 모든 결제를 ID 순서로 잠근다.

결제 없음 또는 모두 ABORTED/EXPIRED이면 종료를 허용한다. 
IN_PROGRESS/UNKNOWN/DONE이 하나라도 있으면 거절하고 아무 상태도 바꾸지 않는다. 
CANCEL에서 READY는 변경 없이 허용한다. 
이후 승인 시작은 반드시 같은 주문 잠금과 READY 상태 재검증을 거쳐야 하므로 취소된 주문의 결제가 진행되지 않도록 TASK-007의 계약에 이 조건을 명시한다.

EXPIRE에서는 주문 기한 도달을 확인하고, 모든 결제 이력에 IN_PROGRESS/UNKNOWN/DONE이 있는지 먼저 검사한다.
차단 상태가 하나라도 있으면 주문 기한이 지났어도 거절하고 READY를 포함한 모든 결제 상태를 유지한다.
차단 상태가 없으면 모든 READY 결제에 expireByOrderExpiration(currentTime, orderExpiresAt)을 호출한다.
READY의 개별 만료 시각이 미래여도 주문 기한에 도달했으면 만료한다.
ABORTED/EXPIRED 이력은 변경하지 않으며, 결제가 없는 경우에도 종료를 허용한다.
CANCEL에서는 기존 계획대로 READY를 변경하지 않고 허용한다.
주문·예약 후속 처리 실패 시 결제 만료도 같은 트랜잭션에서 롤백된다.

| 결제 이력 | 주문 기한 도달 후 EXPIRE 처리 |
|---|---|
| 결제 없음 | 허용 |
| READY 및 ABORTED/EXPIRED만 있음 | 모든 READY를 EXPIRED로 변경하고 허용 |
| IN_PROGRESS 또는 UNKNOWN이 하나라도 있음 | 전체 변경 없이 차단, PG 결과 확인 필요 |
| DONE이 하나라도 있음 | 전체 변경 없이 차단, 결제 성공 반영 필요 |

단위 테스트와 MySQL 통합 테스트로 위 상태 조합을 검증한다. 최신 ABORTED만 보고 과거 UNKNOWN을 놓치지 않아야 한다. READY 결제의 기한이 과거·현재·미래인 경우에도 주문 기한에 따라 동일하게 만료되는지 확인한다. READY와 IN_PROGRESS/UNKNOWN/DONE이 섞이면 READY도 변경되지 않는지 검증한다. 주문 기한 전·정각·후, 결제 없음과 종료 이력만 있는 경우도 검증한다. 호출 후 강제 실패시 전체 READY 결제 만료가 롤백되는지, 결제 상태 갱신이 행 잠금으로 직렬화되는지 확인한다.

MANDATORY로 호출자의 트랜잭션에 참여하고 주문 → Payment(ID 순) → Inventory(ID 순) 잠금 순서를 유지한다.

### Commit

- `feat: 주문 종료 결제 보호 구현 및 통합 검증`

## 최종 검증 조건

- IN_PROGRESS/UNKNOWN/DONE이 하나라도 있으면 주문 기한을 지나도 변경 없이 차단한다.
- 주문 기한에 도달하고 차단 상태가 없으면 개별 결제 기한과 무관하게 모든 READY를 EXPIRED로 변경한다.
- ABORTED/EXPIRED 이력은 만료를 막지 않으며 결제 없는 경우도 허용한다.
- 주문 기한 전에는 만료를 거절하고, 차단 상태가 섞이면 부분 만료가 없다.
- 호출자 실패시 전체 결제 변경이 롤백된다.
- CANCEL에서 READY 유지 및 기존 결제 자체 만료 행위가 보존된다.

## 공통 구현·검증 규칙

- 참조 경로와 변경 경로는 저장소 기준 상대 경로이다. 아래 Java 경로의 접두사 `MAIN`은 `src/main/java/com/ecommerce/project`, `TEST`는 `src/test/java/com/ecommerce/project`이다.
- D 문서의 규칙을 코드보다 우선 확인한다. Application은 Command → UseCase → Result, Presentation은 Request → Command 및 Result → Response 변환을 담당한다.
- 다른 모듈은 `api` 계약만 참조한다. 공개 DTO에 Entity·Repository·다른 모듈의 내부 enum을 노출하지 않는다.
- TDD로 실패하는 의미 있는 테스트부터 작성한다. 한국어 `@DisplayName`, given/when/then을 사용한다. 기존 도메인 객체·테스트를 재사용하고 광범위한 계층 재설계는 하지 않는다.
- MySQL 8.4 Testcontainers와 Flyway로 실제 잠금·커밋·롤백을 검증한다. H2 결과만으로 MySQL 동시성을 통과 처리하지 않는다.
- 각 Task에서 관련 테스트를 실행하고 `./gradlew build`를 검증한다. Java 21·Docker·의존성 다운로드 등 환경 문제로 실행하지 못하면 정확한 실패 사유를 보고하고 완료로 간주하지 않는다.
- 적용된 Flyway 파일 V1~V7을 수정하지 않는다. 필요성이 확인된 스키마 변경만 다음 미사용 버전으로 추가한다. 기존 주문/결제 조회 인덱스를 먼저 활용한다.
- 현재 작업 트리의 `gradlew`, `gradle/wrapper/gradle-wrapper.properties` 및 다른 세션 산출물 변경을 덮어쓰거나 이번 작업의 변경으로 포함하지 않는다.
- Task는 PR 단위, SUB-TASK는 커밋 단위이다. PR 대상은 `v1/feat/order-api`이며 `main` 대상 PR은 사람이 진행한다.
- 한 Task는 하나의 API/실행 진입점에 대한 PR이다. Sub-Task는 실제 변경이 필요한 계층별 커밋이며, 각 계층 테스트를 해당 Sub-Task에 함께 작성한다. 별도 테스트 전용 Sub-Task를 만들지 않는다. 기존 계층에 변경이 필요하지 않으면 형식적인 Sub-Task를 추가하지 않는다.
- Config는 필요한 경우 독립 Sub-Task로 분리한다. 공개 모듈 API의 계약은 API 계층, HTTP Controller와 Scheduler는 Presentation 계층으로 구분한다.

