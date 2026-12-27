# 결제용 주문 조회 및 결과 반영 공개 API 구현 계획

## 작업 정보

- task_id: TASK-002
- depends_on: []
- branch_name: v1/feat/payment-api-task-002
- worktree: .worktree/01a2ad0d-1a7f-7ef2-88b5-081e4e2530c3/task-002

## 목적

결제 모듈이 Order 모듈에 주문 정보를 묻고, 
결제 결과에 따라 주문을 결제 완료·취소·만료 상태로 바꾸어 달라고 요청할 수 있게 한다.

## 작업 범위

결제에 필요한 주문 협력 기능 네 개를 하나의 PR로 제공한다.

| 결제 모듈의 요청 | Order 모듈의 결과 | 코드 이름 |
|---|---|---|
| “주문 100은 누구의 주문이고 얼마인가?” | 소유자·금액·상태·기한 | `GetPaymentOrderApi` |
| “결제 성공을 확인했으니 주문 100을 결제 완료로 바꿔 달라” | 주문 `PAID` 반영 | `MarkOrderPaidApi` |
| “결제 최종 실패를 확인했으니 주문 100을 취소해 달라” | 주문 `CANCELLED` 반영 | `CancelOrderByPaymentApi` |
| “결제 만료를 확인했으니 주문 100을 만료해 달라” | 주문 `EXPIRED` 반영 | `ExpireOrderByPaymentApi` |

이 Task는 결제 기능을 위한 선행 작업이다. 사용자가 직접 호출하는 주문 생성·취소 HTTP API는 포함하지 않는다.

## 참고 문서

- D1: `.agents/infos/domain/payment/usecase.md`
- D4: `.agents/infos/domain/order/aggregate-root.md`
- D5: `.agents/infos/domain/order/internal-object.md`
- D6: `.agents/infos/domain/order/usecase.md`
- A1: `.agents/infos/architecture/module/spring-modulith.md`
- A2: `.agents/infos/architecture/convention/api/Contract.md`
- A5: `.agents/infos/architecture/convention/persist/Repository.md`
- T1: `.agents/infos/testing/test.md`
- A3: `.agents/infos/architecture/convention/application/application.md`
- A10: `.agents/infos/architecture/exception.md`

## 핵심 구현 및 검증 규칙

각 SubTask는 하나의 커밋으로 묶는다. 
먼저 기대하는 동작을 테스트로 작성하고, 그 테스트를 통과하는 코드를 만든 뒤 읽기 쉽게 정리한다. 
이를 테스트 주도 개발(TDD)이라고 한다. 
이미 구현되어 수정할 필요가 없는 계층은 새로 만들지 않는다.

데이터를 주고받는 경계마다 필요한 값만 담은 전달용 객체(DTO)를 사용한다. 
예를 들어 사용자에게 받은 HTTP 요청, 내부 기능에 전달할 Command, Toss에 보낼 요청은 서로 다른 타입으로 만든다. 
사용자 객체 전체나 데이터베이스 조회 기능을 다른 모듈에 넘기는 대신, 필요한 값과 결과를 공개 API로 전달한다.

기존 JPA 도메인 모델은 재사용한다. 
이번 작업 때문에 프로젝트 전체의 저장 구조를 다시 나누지는 않는다. 
업무상 거부 사유는 기존 `BusinessException`과 모듈별 오류 코드로 표현한다. 
예를 들어 없는 결제를 조회하면 결제 모듈의 오류 코드로 응답한다.

실행기가 부모 브랜치 `v1/feat/payment-api`에서 작업 브랜치를 준비한다. 
먼저 끝나야 하는 Task는 `depends_on`에 적혀 있으며, 그 결과가 부모 브랜치에 반영된 다음 후속 Task를 시작한다.

각 Task는 관련 테스트와 `./gradlew build`를 통과해야 한다. 실제 저장·잠금·전체 취소 동작은 MySQL을 띄우는 Testcontainers로 확인한다. PG 연동은 실제 결제 대신 테스트용 HTTP 서버로 확인한다. 실행하지 못한 검증은 성공으로 기록하지 않는다. 저장 구조를 바꿔야 하면 기존 SQL 파일을 고치지 않고, 다음 미사용 버전의 Flyway 파일을 추가한다.

## SubTask 수행 순서

공통 저장소 기능을 준비한 뒤, 조회·결제 완료·취소·만료를 각각 API 계약과 Application 구현으로 나눈다. 아래 순서로 수행하며 각 SubTask는 관련 테스트를 포함한 커밋 하나로 묶는다. 같은 `OrderException`과 통합 테스트 파일은 필요한 항목만 순서대로 보완한다.

## SUB-TASK-001. Persist 계층: 공통 주문 잠금 조회

### 참고 문서

D4, D5, A5, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/persist/OrderRepository.java`
- `src/test/java/com/ecommerce/project/order/internal/persist/OrderRepositoryTest.java`

### 자세한 설명

네 API가 함께 사용할 주문 조회를 먼저 준비한다. 
Order 모듈이 주문 ID로 주문을 찾고, 금액 계산에 필요한 주문 항목도 읽을 수 있게 한다.

예를 들어 두 요청이 주문 `100`을 동시에 변경하려 하면, 한 요청의 처리 중에는 다른 요청이 기다리도록 주문 행에 쓰기 잠금(`PESSIMISTIC_WRITE`)을 건다.
일반 조회와 변경을 위한 잠금 조회는 구현 안에서 구분한다.

모든 변경 흐름은 `Order → Payment ID 오름차순 → Inventory ID 오름차순`으로 잠근다. 
실제 MySQL에서 항목 조회, 미존재 주문, 동일 주문 동시 변경과 잠금 유지 범위를 테스트한다. 
외부 모듈에는 Repository나 잠금용 조회 메서드를 공개하지 않는다.

### Commit

- `feat: 결제 협력 API용 주문 잠금 조회 구현`

## SUB-TASK-002. API 계층: 결제 대상 주문 조회 계약

### 참고 문서

D1, D4, D6, A1, A2

### 변경 대상

- `src/main/java/com/ecommerce/project/order/api/GetPaymentOrderApi.java`
- `src/main/java/com/ecommerce/project/order/api/request/GetPaymentOrderReq.java`
- `src/main/java/com/ecommerce/project/order/api/response/GetPaymentOrderRes.java`

### 자세한 설명

결제 모듈이 Order 모듈에 “주문 100은 누구의 주문이고 얼마인가?”를 물어볼 입력과 결과를 정한다.

입력은 주문 ID다. 
결과에는 `orderId`, `buyerId`, `totalAmount`, `expiresAt`, 공개용 주문 상태 값을 담는다. 
Order 객체, Repository, 내부 상태 enum 전체를 전달하지 않는다.

예를 들어 결과가 `orderId=100`, `buyerId=10`, `totalAmount=30000`, `status=READY`라면 결제 모듈은 소유자와 금액을 검사할 수 있다. 
ORD-UC-028에 따라 READY 상태로 모든 예약의 RESERVED 유지도 확인한다. 
Inventory 재조회와 `allReserved` 필드, 불필요한 주문 항목 ID 목록은 추가하지 않는다.

없는 주문은 주문 없음 오류를 반환한다. 
조회한 정보를 바탕으로 같은 트랜잭션에서 변경할 때는 Order 모듈 안에서 주문 잠금을 획득하고 유지한다는 호출 조건도 명시한다.

### Commit

- `feat: 결제 대상 주문 조회 공개 계약 정의`

## SUB-TASK-003. Application 계층: 결제 대상 주문 조회 구현

### 참고 문서

D1, D4, D6, A3, A5, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/application/GetPaymentOrderApiImpl.java`
- `src/main/java/com/ecommerce/project/order/internal/exception/OrderException.java`
- `src/test/java/com/ecommerce/project/order/internal/application/GetPaymentOrderApiImplTest.java`
- `src/test/java/com/ecommerce/project/order/OrderPaymentApiIntegrationTest.java`

### 자세한 설명

Order 모듈이 주문 조회 요청을 받아 주문 정보와 항목 금액 합계를 응답으로 만든다.
금액 계산은 기존 `Order.getTotalAmount()`를 사용한다.

예를 들어 항목 금액이 10000원과 20000원이면 총액 30000원을 반환한다. 
READY 상태에서 예약 유지 조건을 확인할 수 있다는 계약을 적용하고, 
Inventory를 다시 호출하지 않는다. 
준비 상태 외의 주문도 현재 정보를 반환하며, 결제 허용 여부는 결제 유스케이스가 판단한다.

정상 조회, 잘못된 입력, 없는 주문, 총액 계산, 공개 상태 변환을 테스트한다. 
같은 트랜잭션의 후속 변경이 끝날 때까지 주문 잠금이 유지되는지도 통합 테스트로 확인한다. 
저장소의 세부 잠금 동작은 SUB-TASK-001의 검증을 재사용한다.

### Commit

- `feat: 결제 대상 주문 정보 조회 구현`

## SUB-TASK-004. API 계층: 주문 결제 완료 반영 계약

### 참고 문서

D1, D4, D5, A1, A2

### 변경 대상

- `src/main/java/com/ecommerce/project/order/api/MarkOrderPaidApi.java`
- `src/main/java/com/ecommerce/project/order/api/request/MarkOrderPaidReq.java`
- `src/main/java/com/ecommerce/project/order/api/response/MarkOrderPaidRes.java`

### 자세한 설명

결제 모듈이 “PG에서 성공을 확인했으니 주문 100을 결제 완료로 바꿔 달라”고 요청하는 API를 정한다. 
입력은 주문 ID이고, 결과에는 처리한 주문 ID와 공개용 주문 상태를 담는다.

이 API는 결제 모듈이 PG의 최종 성공을 확인한 뒤 호출한다. 
API 자체가 PG에 통신하거나 재고를 확정하는 기능은 아니다. 
READY 주문만 PAID로 변경할 수 있다는 조건과, 주문이 없거나 현재 상태에서 변경할 수 없을 때의 오류를 명시한다.

주문과 예약을 함께 저장할 수 있도록 호출자가 시작한 결과 반영 트랜잭션에 참여하며 주문 변경만 따로 확정하지 않는다는 조건도 적는다.

### Commit

- `feat: 주문 결제 완료 반영 공개 계약 정의`

## SUB-TASK-005. Application 계층: 주문 결제 완료 반영 구현

### 참고 문서

D1, D4, D5, A3, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/application/MarkOrderPaidApiImpl.java`
- `src/main/java/com/ecommerce/project/order/internal/exception/OrderException.java`
- `src/test/java/com/ecommerce/project/order/internal/application/MarkOrderPaidApiImplTest.java`
- `src/test/java/com/ecommerce/project/order/OrderPaymentApiIntegrationTest.java`

### 자세한 설명

Order 모듈이 주문을 잠근 상태로 확인하고 기존 `Order.pay()`를 호출한다.
PAID에 같은 변경을 반복하려는 경우도 도메인의 허용 전이 규칙을 적용한다.

다른 변경 API와 마찬가지로 호출자의 트랜잭션에 참여한다(`REQUIRED`). 
단위 테스트에서는 성공·잘못된 입력·미존재·상태 충돌을 확인한다. 통합 테스트에서는 이 API가 주문을 PAID로 바꾼 뒤 호출자에서 예외가 나면, 별도 조회에서 주문이 다시 READY임을 확인한다.

실제 재고 확정과 함께하는 전체 성공·실패 검증은 TASK-004가 담당한다. 주문 API에서는 PG 통신이나 Inventory 호출을 추가하지 않는다.

### Commit

- `feat: 주문 결제 완료 상태 반영 구현`

## SUB-TASK-006. API 계층: 결제 최종 실패에 따른 주문 취소 계약

### 참고 문서

D1, D4, D5, D6, A1, A2

### 변경 대상

- `src/main/java/com/ecommerce/project/order/api/CancelOrderByPaymentApi.java`
- `src/main/java/com/ecommerce/project/order/api/request/CancelOrderByPaymentReq.java`
- `src/main/java/com/ecommerce/project/order/api/response/CancelOrderByPaymentRes.java`

### 자세한 설명

결제 모듈이 “PG의 최종 실패를 확인했으니 주문 100을 취소해 달라”고 요청하는 API를 정한다. 입력은 주문 ID이고, 결과에는 주문 ID와 공개용 취소 상태를 담는다.

예를 들어 승인 결과가 ABORTED로 확정된 뒤 호출한다. 응답이 늦는다는 이유만으로 호출하지 않으며, IN_PROGRESS나 UNKNOWN 결제를 임의로 종료하는 용도로 사용하지 않는다.

READY 주문을 CANCELLED로 변경한다는 조건과 입력 오류·미존재·상태 충돌을 명시한다. ORD-UC-029에 따라 호출자가 모든 예약 해제까지 같은 트랜잭션으로 처리하고, 어느 단계라도 실패하면 주문 변경도 함께 취소한다는 책임을 명시한다.

### Commit

- `feat: 결제 실패에 따른 주문 취소 공개 계약 정의`

## SUB-TASK-007. Application 계층: 결제 최종 실패에 따른 주문 취소 구현

### 참고 문서

D1, D4, D5, D6, A3, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/application/CancelOrderByPaymentApiImpl.java`
- `src/main/java/com/ecommerce/project/order/internal/exception/OrderException.java`
- `src/test/java/com/ecommerce/project/order/internal/application/CancelOrderByPaymentApiImplTest.java`
- `src/test/java/com/ecommerce/project/order/OrderPaymentApiIntegrationTest.java`

### 자세한 설명

Order 모듈이 요청한 주문을 잠근 상태로 확인하고 기존 `Order.cancel()`로 READY에서 CANCELLED로 변경한다. 정상 변경, 잘못된 입력, 없는 주문, PAID·CANCELLED·EXPIRED 상태에서의 변경 거부를 테스트한다.

API는 호출자의 트랜잭션에 참여한다. 예를 들어 주문을 취소한 뒤 상위 결제 처리에서 예약 해제가 실패하면, 주문 취소도 함께 롤백되어 READY로 돌아와야 한다. 이 Task에서는 호출자의 예외로 롤백 참여를 통합 검증한다.

모든 실제 예약 해제와 중간 실패 시 전체 복원은 TASK-004의 결과 반영 통합 테스트에서 검증한다. 이 API 자체가 예약을 해제하거나 주문 취소를 독립 커밋하지 않는다.

### Commit

- `feat: 결제 최종 실패에 따른 주문 취소 구현`

## SUB-TASK-008. API 계층: 결제 만료에 따른 주문 만료 계약

### 참고 문서

D1, D4, D5, D6, A1, A2

### 변경 대상

- `src/main/java/com/ecommerce/project/order/api/ExpireOrderByPaymentApi.java`
- `src/main/java/com/ecommerce/project/order/api/request/ExpireOrderByPaymentReq.java`
- `src/main/java/com/ecommerce/project/order/api/response/ExpireOrderByPaymentRes.java`

### 자세한 설명

결제 모듈이 “결제 만료를 확인했으니 주문 100도 만료해 달라”고 요청하는 API를 정한다. 입력에는 주문 ID와 만료 판단에 사용할 현재 시각을 담고, 결과에는 주문 ID와 공개용 만료 상태를 담는다.

예를 들어 주문 기한이 10시이면 현재 시각이 9시 59분일 때는 만료할 수 없고, 10시가 되면 만료 조건을 충족한다. 준비 상태인 주문의 기한과 READY 상태를 모두 확인한다.

PG 조회가 필요한 결제는 호출자가 PG 결과를 먼저 확인한다. Order 모듈은 PG에 통신하지 않는다. ORD-UC-029에 따라 호출자가 주문 만료와 전체 예약 해제를 한 트랜잭션으로 처리한다는 조건을 명시한다.

### Commit

- `feat: 결제 만료에 따른 주문 만료 공개 계약 정의`

## SUB-TASK-009. Application 계층: 결제 만료에 따른 주문 만료 구현

### 참고 문서

D1, D4, D5, D6, A3, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/application/ExpireOrderByPaymentApiImpl.java`
- `src/main/java/com/ecommerce/project/order/internal/exception/OrderException.java`
- `src/test/java/com/ecommerce/project/order/internal/application/ExpireOrderByPaymentApiImplTest.java`
- `src/test/java/com/ecommerce/project/order/OrderPaymentApiIntegrationTest.java`

### 자세한 설명

Order 모듈이 주문을 잠근 상태로 확인하고, 요청받은 현재 시각으로 기존 `Order.expire(currentTime)`를 호출한다. API 내부에서 임의의 현재 시각을 새로 읽지 않는다.

예를 들어 기한이 10시인 READY 주문은 9시 59분에는 거부하고, 10시와 그 이후에는 EXPIRED로 변경한다. 기한 직전·동일·직후, 잘못된 입력과 시각 누락, 미존재 주문, 변경할 수 없는 상태를 테스트한다.

호출자의 트랜잭션에 참여해 주문을 변경한다. 이후 상위 처리에서 예외가 발생하면 주문이 READY로 복원되는지 통합 테스트한다. 실제 전체 예약 해제·중간 실패·동시 만료의 검증은 TASK-008에서 수행한다. 이 API에서는 PG 조회나 Inventory 예약 변경을 직접 실행하지 않는다.

### Commit

- `feat: 결제 만료에 따른 주문 만료 구현`

## 주문 상태와 예약 보장

D6의 ORD-UC-028은 저장된 주문이 `READY`인 동안 모든 예약이 `RESERVED`임을 보장한다. 주문 조회 API는 이 보장을 공개 계약으로 전달한다.

ORD-UC-029에 따라 주문 취소·만료 API를 부르는 상위 유스케이스는 모든 예약 해제까지 같은 트랜잭션에서 처리해야 한다. 이 Task의 주문 API가 주문 상태를 바꾸고, TASK-004와 TASK-008의 결과 반영기가 기존 Inventory 공개 API로 전체 예약을 변경한다. 각 API가 따로 커밋하지 않도록 한다.

예를 들어 재고 해제 도중 실패하면 주문도 `READY`로 돌아오고 모든 예약도 `RESERVED`로 돌아와야 한다. 주문 `READY`와 일부 또는 전체 예약 `RELEASED`가 함께 커밋되는 것을 허용하지 않는다. 이 책임은 추가 조회 API가 아니라 트랜잭션과 잠금 규칙으로 검증한다. 일반 구매자 주문 취소 HTTP 기능은 여전히 이번 범위에 포함하지 않으며, 해당 기능을 구현할 때도 같은 규칙을 적용해야 한다.

## 최종 검증 조건

- 결제 모듈은 공개 API의 값만 사용해 주문을 확인하고 변경하며 Order·Inventory의 내부 객체를 직접 읽지 않는다.
- 재고 처리 실패 등으로 결제 트랜잭션이 취소되면 주문 변경도 함께 취소된다.
- 주문 상태 변경 규칙과 주문 당시 상품·가격 정보가 유지되는지 테스트한다.
- 주문 조회는 Inventory 조회 API 없이 동작하며, 응답에 중복 예약 확인 필드와 불필요한 항목 ID를 담지 않는다.
