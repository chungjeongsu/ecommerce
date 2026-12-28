# 주문 결제 결과 반영 API 구현 계획

## 작업 정보

- task_id: TASK-009
- depends_on: [TASK-006, TASK-008]
- branch_name: v1/feat/order-api-task-009
- worktree: .worktree/01a2a688-4551-7e82-bb96-3a90bdfe2e10/task-009

## 목적

ApplyOrderPaymentResultApi 하나로 확정된 PG 결과를 주문 최종 상태에 반영한다.

## 작업 범위

PAID/CANCELLED/EXPIRED 결과 반영과 중복/상충 처리만 구현한다. Payment/Inventory 후속 실행의 소유자는 Payment 호출자이며 PG 연동·Webhook은 이번 범위가 아니다.

## 참고 문서

- D: `.agents/infos/domain/order/aggregate-root.md`, `.agents/infos/domain/order/internal-object.md`, `.agents/infos/domain/payment/usecase.md` (PAY-UC-003~007,019~027,041,060~064)
- A: `.agents/infos/architecture/module/spring-modulith.md`, `.agents/infos/architecture/convention/api/api.md`, `.agents/infos/architecture/convention/application/ApiImpl.md`, `.agents/infos/architecture/exception.md`
- T: `.agents/infos/testing/test.md`
- BASE: `MAIN/order/internal/domain/Order.java`, `MAIN/order/internal/persist/OrderRepository.java`, `MAIN/inventory/api/ConfirmInventoryReservationApi.java`, `MAIN/inventory/api/ReleaseInventoryReservationApi.java`

## 의존 관계 및 충돌 관리

TASK-008의 결과 반영 준비 계약과 TASK-006의 자동 만료 흐름까지 통합된 상태에서 전체 회귀를 수행한다.

## SUB-TASK-001. API 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/order/api/ApplyOrderPaymentResultApi.java`
- `src/main/java/com/ecommerce/project/order/api/request/ApplyOrderPaymentResultReq.java`
- `src/main/java/com/ecommerce/project/order/api/response/ApplyOrderPaymentResultRes.java`

### 자세한 설명

입력 orderId/outcome(PAID,CANCELLED,EXPIRED)/amount(long)/confirmedAt, 응답 orderId/공개 상태/changed를 정의한다. 
ID 양수·금액 0 이상·결과/시각 필수, 검증된 PG 확정 결과만 호출, MANDATORY 및 TASK-008의 주문 선행 잠금을 계약에 명시한다.

### Commit

- `feat: 확정 결제 결과 주문 반영 공개 계약 추가`

## SUB-TASK-002. Domain 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/test/java/com/ecommerce/project/order/internal/domain/OrderTest.java`

### 자세한 설명

기존 Order.pay/cancel/expire를 재사용하고 READY에서만 최종 상태로 전이한다는 테스트를 보완한다. 
중복 처리 여부는 상태 전이 전 Application에서 판단한다. 
임의 Setter나 일반 취소 보호를 우회하는 도메인 행위를 추가하지 않는다.

### Commit

- `test: 결제 결과에 따른 주문 상태 전이 검증`

## SUB-TASK-003. Application 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/application/ApplyOrderPaymentResultApiImpl.java`
- `src/main/java/com/ecommerce/project/order/internal/exception/OrderErrorCode.java`
- `src/test/java/com/ecommerce/project/order/internal/application/ApplyOrderPaymentResultApiImplTest.java`
- `src/test/java/com/ecommerce/project/order/OrderPaymentApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/order/OrderModuleBoundaryTest.java`

### 자세한 설명

내부 모듈용 입력은 orderId, 확정 결과(PAID/CANCELLED/EXPIRED), amount(long), confirmedAt(LocalDateTime)으로 정의한다. ID는 양수, 금액은 0 이상, 결과와 시각은 필수이며 PAID의 amount는 주문 총액과 일치해야 한다. HTTP로 임의 결제 완료를 노출하지 않는다. 성공 결과는 총액 일치를 확인하고 READY → PAID, 최종 실패는 READY → CANCELLED, PG가 만료를 확인한 결과는 기한 확인 후 READY → EXPIRED로 반영한다. PAID 반영은 확정된 PG 성공 결과이므로 로컬 현재 시각이 기한을 지났다는 이유만으로 버리지 않는다.

이 API는 Payment 결과가 검증·확정된 흐름에서만 사용한다는 신뢰 계약을 명시한다. TASK-003의 일반 취소/만료 보호 API를 호출하여 이미 확정된 결과를 다시 차단하지 않는다. 트랜잭션은 호출자의 결과 반영 트랜잭션에 MANDATORY로 참여한다. 이미 같은 최종 상태인 경우 changed=false, 상충하는 최종 상태는 409 오류로 처리한다.

이 API는 주문 변경만 담당한다. Payment 호출자가 같은 트랜잭션에서 Payment 상태 변경, 주문 결과 반영, Inventory 확정/해제를 조정한다. 실제 결과 반영 호출 전에 `PrepareOrderPaymentResultApi`로 주문을 먼저 잠그도록 명시한다. 이 API의 입력은 orderId, 반환은 orderId/totalAmount/공개 상태 값이다. MANDATORY 트랜잭션에서 Root를 잠그며 기한·READY 검증 없이 이미 종료된 주문도 반환하여 중복 결과 처리를 지원한다. 이는 기한/READY를 검증하는 GetPayableOrderApi와 다른 결과 반영 준비 계약이다. 내부 Repository를 노출하지 않는다.

공개 API 호출 계약, 미존재·소유권·권한·기한·상태 오류, 결제 금액 일치, 중복 결과의 무변경, 상충 결과 거절을 검증한다. 아직 Payment 승인 흐름이 없으므로 테스트에서 명시적 실제 트랜잭션으로 주문 잠금 → Payment 변경 → 주문 API → Inventory API를 조합해 성공 반영과 중간 실패시 전체 롤백을 검증한다. 일반 구매자 취소 경로와 PG 확정 실패 경로가 구분되는지도 확인한다.

결제 승인 시작과 주문 취소가 동일 주문 잠금으로 직렬화되는 협력 테스트를 작성한다. 취소가 먼저 커밋하면 후행 결제 시작의 주문 재검증이 거절되고, 결제 IN_PROGRESS가 먼저 커밋하면 후행 취소가 차단되는지 검증한다. 이는 공개 계약을 준수하는 호출자의 동작 검증이며 실제 PG 연동의 완료로 간주하지 않는다. production 코드의 모듈 간 참조가 모두 api에 한정되는지 검증한다.

TASK-008의 준비 API는 재구현하지 않고 공개 계약을 호출한다. 이미 같은 상태인 PAID 결과에서도 금액 검증을 먼저 수행하여 잘못된 확정 금액을 숨기지 않는다. 동일 결과는 changed=false를 반환하고 호출자는 재고 후속 처리를 반복하지 않는다. 마지막 Task에서 전체 test/build와 기존 상품·재고 회귀 테스트를 수행한다.

### Commit

- `feat: 확정 결제 결과 주문 반영과 원자성 검증`

## 최종 검증 조건

- READY에서 허용된 최종 상태로만 변경되며 PAID는 금액이 일치한다.
- 같은 결과는 changed=false이고 상충 최종 상태는 409 오류이다.
- 테스트 호출자에서 Payment 변경·주문 반영·Inventory 처리 중간 실패시 전체 롤백된다.
- 모듈 경계 및 전체 test/build 검증을 통과한다.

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

