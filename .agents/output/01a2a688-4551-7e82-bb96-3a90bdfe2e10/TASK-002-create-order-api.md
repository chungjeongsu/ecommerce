# 주문 생성 API 구현 계획

## 작업 정보

- task_id: TASK-002
- depends_on: [TASK-001]
- branch_name: v1/feat/order-api-task-002
- worktree: .worktree/01a2a688-4551-7e82-bb96-3a90bdfe2e10/task-002

## 목적

POST /orders 하나에서 주문 생성과 재고 예약을 원자적으로 처리하고 재고 부족 목록을 반환한다.

## 작업 범위

ORD-UC-001~017,025~027과 주문·항목 불변식을 구현한다. 기존 도메인/저장소를 활용하고 주문 항목 수정 API는 추가하지 않는다.

## 참고 문서

- D: `.agents/infos/domain/order/aggregate-root.md`, `.agents/infos/domain/order/internal-object.md`, `.agents/infos/domain/order/usecase.md`
- A: `.agents/infos/architecture/convention/application/application.md`, `.agents/infos/architecture/convention/application/Command.md`, `.agents/infos/architecture/convention/application/Result.md`, `.agents/infos/architecture/convention/application/UseCaseImpl.md`, `.agents/infos/architecture/convention/presentation/presentation.md`, `.agents/infos/architecture/convention/config/config.md`, `.agents/infos/architecture/exception.md`
- T: `.agents/infos/testing/test.md`, `.agents/infos/architecture/tool/flyway.md`
- BASE: `MAIN/order/internal/domain/Order.java`, `MAIN/order/internal/domain/OrderItem.java`, `MAIN/inventory/internal/application/ReserveInventoryUseCaseImpl.java`, `MAIN/inventory/api/request/ReserveInventoryReq.java`, `MAIN/product/api/response/GetOrderableVariantRes.java`

## SUB-TASK-001. Domain 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/domain/Order.java`
- `src/main/java/com/ecommerce/project/order/internal/domain/OrderItem.java`
- `src/test/java/com/ecommerce/project/order/internal/domain/OrderTest.java`
- `src/test/java/com/ecommerce/project/order/internal/domain/OrderItemTest.java`

### 자세한 설명

기존 Order/OrderItem 행위를 재사용하고 누락된 불변식 테스트를 보완한다. 
항목 non-empty·중복 Variant 금지·수량 1~100·스냅샷 불변·long 금액 오버플로·expiresAt > createdAt을 검증한다. 
이미 충족하는 구현은 수정하지 않는다.

### Commit

- `test: 주문 생성 도메인 불변식 보완`

## SUB-TASK-002. Config 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/config/OrderProperties.java`
- `src/main/java/com/ecommerce/project/order/internal/config/OrderConfig.java`
- `src/main/resources/application.yaml`

### 자세한 설명

Clock을 주입 가능하게 구성하고 `order.expiration-duration`을 양수 Duration으로 바인딩한다.

도메인 전용 YAML 설정은 최상위 도메인 이름 아래에 모은다. 
주문은 `order:`, 다른 도메인은 해당 설정이 필요해질 때 `payment:`, `inventory:`, `product:`, `user:` 아래에 정의한다. 
사용하지 않는 도메인 설정 블록은 만들지 않는다. 
Spring 등 프레임워크 설정은 기존 표준 접두사를 유지한다.

`OrderProperties`는 `@ConfigurationProperties(prefix = "order")`로 주문 설정을 바인딩한다. 
기능별 세부 설정은 필요에 따라 그 아래 중첩 구조로 묶는다. 
TASK-002의 YAML은 다음과 같다.

```yaml
order:
  expiration-duration: 30m
```

문서에 고정 수치가 없어 기본 30m를 제안한다. 
고정 Clock을 사용하는 테스트와 잘못된 설정 검증을 Application 테스트에 연결한다.

### Commit

- `feat: 주문 생성 시각과 유효 시간 설정 추가`

## SUB-TASK-003. Application 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/application/usecase/CreateOrderUseCase.java`
- `src/main/java/com/ecommerce/project/order/internal/application/command/CreateOrderCommand.java`
- `src/main/java/com/ecommerce/project/order/internal/application/result/CreateOrderResult.java`
- `src/main/java/com/ecommerce/project/order/internal/application/CreateOrderUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/order/internal/application/result/CreateOrderSuccessResult.java`
- `src/main/java/com/ecommerce/project/order/internal/application/result/CreateOrderFailureResult.java`
- `src/main/java/com/ecommerce/project/order/internal/exception/OrderErrorCode.java`
- `src/test/java/com/ecommerce/project/order/internal/application/CreateOrderUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/order/CreateOrderTransactionIntegrationTest.java`
- `src/test/java/com/ecommerce/project/order/InventoryModuleBoundaryTest.java`

### 자세한 설명

입력은 buyerId 및 variantId/quantity 목록이다. 
ID 양수, 목록 non-empty, 중첩 항목 non-null, 수량 1~100, 중복 Variant를 검증한다. 
권한 확인 후 Product의 GetOrderableVariantApi로 판매 가능 여부와 스냅샷을 가져온다. 
옵션 조합은 반환 옵션 순서대로 `옵션명: 값`을 `, `로 연결하고 옵션이 없으면 빈 문자열로 보존한다. 
계산은 long이며 곱셈·합계 오버플로를 검증한다.

Clock에서 현재 시각을 얻어 Domain에 전달한다. 
주문 유효 시간은 문서에 수치가 없어 이번 승인 계획에서 설정 가능한 `order.expiration-duration=30m`를 제안한다. 
양수 Duration만 허용하고 만료 주기는 TASK-006에서 설정한다.
Clock은 테스트에서 고정할 수 있게 주입한다.

CreateOrderResult를 sealed interface로 선언하고 성공/실패 record를 구현한다. 
성공은 내부 orderId와 외부 orderCode를 포함하고, 
실패의 shortages는 variantId, displayName, requestedQuantity, availableQuantity를 포함한다.

Controller가 CreateOrderUseCase를 호출하면 UseCase가 최상위 트랜잭션을 시작한다.
ReserveInventoryApi와 재고 예약 UseCase는 이 주문 트랜잭션에 참여한다.
주문 생성·항목 저장·재고 예약은 하나의 트랜잭션에서 함께 커밋하거나 롤백한다.

기존 Inventory 계약은 실제 orderId와 orderItemId가 필요하므로
주문·항목을 먼저 saveAndFlush하여 ID를 확보한 뒤 ReserveInventoryApi를 호출한다.
flush는 INSERT를 실행하는 것이며 커밋은 아니다.

주문 생성에는 기본 격리 수준을 사용한다.
기존 Inventory 구현은 재고와 예약 목록을 함께 FOR UPDATE로 조회하므로
주문 트랜잭션에 READ_COMMITTED를 별도로 지정하지 않는다.
Inventory의 기존 READ_COMMITTED 선언은 유지하며, 주문 트랜잭션에 참여할 때는 주문의 격리 수준을 따른다.

재고 부족 응답을 받으면 상품 스냅샷과 결합하여 모든 부족 항목을 담은 CreateOrderFailureResult를 만든다.
TransactionAspectSupport.currentTransactionStatus().setRollbackOnly()로 현재 주문 트랜잭션에 롤백을 표시하고 실패 Result를 반환한다.
UseCase 메서드 종료 시 Spring 트랜잭션 프록시가 실제 롤백을 완료한 뒤 Controller가 실패 Result를 받는다.
Controller는 이를 HTTP 409와 CreateOrderFailureRes로 변환한다.
예약 성공 시에는 트랜잭션 커밋 후 성공 Result를 전달한다.
예약 중 예기치 않은 예외가 발생해도 주문·항목·예약 변경을 모두 롤백한다.

```text
Controller → 주문 UseCase: 트랜잭션 시작
               ↓
          주문·항목 INSERT 및 ID 확보
               ↓
          같은 트랜잭션에서 재고 예약
               ├─ 성공: 성공 Result 반환 → Spring 커밋 → Controller HTTP 201
               └─ 부족: 롤백 표시 후 실패 Result 반환 → Spring 롤백 → Controller HTTP 409
```

실패하는 단위 테스트부터 작성하고 실제 MySQL에서 성공 커밋·재고 부족 롤백·예약 예외 롤백·마지막 재고 경합을 검증한다.
통합 테스트는 Controller에서 호출하는 것과 같이 외부 트랜잭션 없이 Spring 프록시를 통해 주문 UseCase를 호출한다.
실패 시 프록시 호출이 실패 Result를 정상 반환하고, 종료 후 별도 트랜잭션으로 조회했을 때 주문·항목·예약이 남지 않는지 확인한다.
REPEATABLE_READ에서는 주문의 선행 사용자·상품 조회로 스냅샷이 형성된 후에도 최신 재고 예약을 반영하여 초과 예약이 발생하지 않는지 검증한다.
기존 OrderRepository.saveAndFlush를 사용하므로 형식적인 Persist 변경은 만들지 않는다.

### Commit

- `feat: 주문 생성과 원자적 재고 예약 구현 및 검증`

## SUB-TASK-004. Presentation 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/presentation/controller/OrderController.java`
- `src/main/java/com/ecommerce/project/order/internal/presentation/request/CreateOrderReq.java`
- `src/main/java/com/ecommerce/project/order/internal/presentation/response/CreateOrderRes.java`
- `src/main/java/com/ecommerce/project/order/internal/presentation/response/CreateOrderFailureRes.java`
- `src/test/java/com/ecommerce/project/order/internal/presentation/controller/OrderControllerTest.java`
- `src/test/java/com/ecommerce/project/order/CreateOrderApiIntegrationTest.java`

### 자세한 설명

`POST /orders`에서 입력을 검증하고 Command로 변환한다. 
성공은 HTTP 201과 외부 주문번호 orderCode를 반환한다. 내부 orderId 및 orderItemId는 HTTP 응답에 노출하지 않는다. 재고 부족은 HTTP 409와 부족 목록을 반환한다. 
일반 비즈니스 오류는 기존 BusinessException/ErrorResponse 형식을 사용한다. 
권한 실패 403, 중복 항목 등 요청 오류 400, 없는 상품·Variant 404를 명확히 구분한다.
Application은 HTTP 타입에 의존하지 않는다.

실제 User/Product/Inventory와 주문 생성 HTTP 요청으로 READY 주문·항목·RESERVED 예약의 커밋을 검증한다. 
복수 재고 부족의 전체 목록, 주문·항목·예약이 모두 미저장인 결과, 예약 예외의 롤백, 반복 주문 허용, 상품명·가격 변경 후 기존 스냅샷 보존을 검증한다. 
가격/금액 오버플로와 입력 경계의 누락된 도메인 테스트만 보완한다. 
동시 주문으로 마지막 재고를 경쟁시켜 초과 예약이 없고 패자의 주문이 남지 않는지 별도 스레드·트랜잭션으로 확인한다.

HTTP 입력·응답·권한 실패와 일반 오류의 매핑을 이 계층 테스트에 포함한다. 
buyerId 전달은 기존 sellerId 방식과 동일한 역할 검증이며 로그인 인증 구현으로 간주하지 않는다.

### Commit

- `feat: 주문 생성 HTTP 진입점과 응답 검증`

## 최종 검증 조건

- 주문 설정이 `order:` 아래에 정의되고 `OrderProperties`의 `order` 접두사로 바인딩된다.
- 성공은 201 및 orderCode를 반환하고 READY 주문·항목·예약을 함께 커밋한다. HTTP 응답에는 내부 orderId/orderItemId가 없다.
- 부족한 모든 항목을 409로 반환하며 주문·항목·예약이 남지 않는다.
- 스냅샷 보존·금액 규칙·초과 예약 방지·요청 오류를 검증한다.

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

