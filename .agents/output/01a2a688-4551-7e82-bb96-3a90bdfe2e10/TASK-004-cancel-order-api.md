# 주문 취소 API 구현 계획

## 작업 정보

- task_id: TASK-004
- depends_on: [TASK-001, TASK-002, TASK-003]
- branch_name: v1/feat/order-api-task-004
- worktree: .worktree/01a2a688-4551-7e82-bb96-3a90bdfe2e10/task-004

## 목적

POST /orders/{orderCode}/cancel 하나에서 본인 주문을 취소하고 예약을 해제한다.

## 작업 범위

구매자 권한·소유권·READY·결제 보호 검증과 주문/재고의 단일 트랜잭션 취소를 구현한다.

## 참고 문서

- D: `.agents/infos/domain/order/aggregate-root.md`, `.agents/infos/domain/order/usecase.md`, `.agents/infos/domain/inventory/usecase.md` (INV-UC-021~024), `.agents/infos/domain/payment/usecase.md`
- A: `.agents/infos/architecture/convention/application/application.md`, `.agents/infos/architecture/convention/presentation/EntryPoint.md`, `.agents/infos/architecture/convention/config/config.md`, `.agents/infos/architecture/convention/persist/persist.md`, `.agents/infos/architecture/exception.md`
- T: `.agents/infos/testing/test.md`
- BASE: `MAIN/order/internal/domain/Order.java`, `MAIN/order/internal/persist/OrderRepository.java`, `MAIN/inventory/api/ReleaseInventoryReservationApi.java`

## 의존 관계 및 충돌 관리

TASK-002의 OrderController/OrderErrorCode를 확장하므로 먼저 병합한다. 
TASK-001·003의 공개 계약이 필요하다.

## SUB-TASK-001. Persist 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/persist/OrderRepository.java`
- `src/test/java/com/ecommerce/project/order/internal/persist/OrderRepositoryTest.java`

### 자세한 설명

orderCode로 Root를 비관적 쓰기 잠금하여 조회한다. 
항목은 같은 트랜잭션에서 로딩하며 MySQL fetch join 잠금 제약시 Root 잠금과 항목 로딩을 분리한다. 
저장소 통합 테스트로 조회·누락·잠금 대기를 검증한다.

### Commit

- `feat: 취소 대상 주문 잠금 조회 추가`

## SUB-TASK-002. Application 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/application/usecase/CancelOrderUseCase.java`
- `src/main/java/com/ecommerce/project/order/internal/application/command/CancelOrderCommand.java`
- `src/main/java/com/ecommerce/project/order/internal/application/result/CancelOrderResult.java`
- `src/main/java/com/ecommerce/project/order/internal/application/CancelOrderUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/order/internal/exception/OrderErrorCode.java`
- `src/test/java/com/ecommerce/project/order/internal/application/CancelOrderUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/order/CancelOrderTransactionIntegrationTest.java`

### 자세한 설명

`POST /orders/{orderCode}/cancel`에서 buyerId를 받아 구매자 권한과 소유권을 확인한다. 
UUID orderCode로 Root를 비관적 쓰기 잠금하고 필요한 items를 같은 트랜잭션에서 읽는다. 
MySQL fetch join 잠금의 제약이 있으면 Root 잠금과 항목 로딩을 분리한다. 
주문 → Payment(ID 오름차순) → Inventory(ID 오름차순) 잠금 순서를 유지한다.

READY 확인 후 잠근 주문의 expiresAt을 orderExpiresAt으로 전달하여 
PrepareOrderTerminationApi(CANCEL)를 호출하고 허용된 경우에만 
Order.cancel()과 ReleaseInventoryReservationApi를 실행한다.
전체는 하나의 트랜잭션이다. 
재고 해제 실패시 주문 취소도 롤백한다. 
없는 주문 404, 비구매자·타인 주문 403, 종료 상태·결제 차단 409를 기존 예외 응답으로 반환한다. 
중복 취소는 409로 거절하여 예약을 재해제하지 않는다. 성공은 HTTP 200과 orderCode/상태를 반환한다.

Order.cancel()은 기존 도메인 행위를 재사용한다. 
Application 단위 테스트와 MySQL 트랜잭션 통합 테스트로 구매자·소유권·종료 상태·결제 차단·재고 해제 실패 롤백을 검증한다. 
잠금 순서는 주문 → Payment(ID 오름차순) → Inventory(ID 오름차순)이다.

### Commit

- `feat: 본인 주문 취소 유스케이스 구현 및 검증`

## SUB-TASK-003. Presentation 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/presentation/controller/OrderController.java`
- `src/main/java/com/ecommerce/project/order/internal/presentation/request/CancelOrderReq.java`
- `src/main/java/com/ecommerce/project/order/internal/presentation/response/CancelOrderRes.java`
- `src/test/java/com/ecommerce/project/order/internal/presentation/controller/OrderControllerTest.java`
- `src/test/java/com/ecommerce/project/order/CancelOrderApiIntegrationTest.java`

### 자세한 설명

요청 buyerId와 경로 orderCode를 Command로 변환한다. 
성공은 200과 orderCode/상태, 미존재 404, 권한·소유권 실패 403, 종료 상태·중복 취소·결제 차단 409를 검증한다. 
입력 오류 400 및 일반 BusinessException 응답을 기존 형식으로 유지한다. 
사용자 역할 조회를 로그인 인증으로 설명하지 않는다.

### Commit

- `feat: 주문 취소 HTTP 진입점과 응답 검증`

## 최종 검증 조건

- 본인의 READY 주문만 취소하고 재고 예약이 RELEASED로 변경된다.
- 결제 진행/불확실/성공 이력이 있으면 주문과 예약을 유지한다.
- 재고 해제 실패와 중복 요청에서도 부분 취소·중복 해제가 없다.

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

