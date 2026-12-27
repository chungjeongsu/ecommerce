# 결제 생성 API 구현 계획

## 작업 정보

- task_id: TASK-003
- depends_on: [TASK-001, TASK-002]
- branch_name: v1/feat/payment-api-task-003
- worktree: .worktree/01a2ad0d-1a7f-7ef2-88b5-081e4e2530c3/task-003

## 목적

구매자가 자신의 주문에 대해 결제를 시작할 준비를 요청하면, 
조건을 확인하고 새 결제 번호를 발급한다.

## 작업 범위

사용자가 `POST /payments`에 `buyerId`, `orderId`, `amount`를 보낸다. 
예를 들어 구매자 `10`이 주문 `100`의 금액 `30000`으로 요청하면, 
검증 후 새 결제를 준비 상태(`READY`)로 저장하고 HTTP `201`을 반환한다.

응답에는 `paymentId`, `orderId`, `amount`, `status`, 
Toss에 전달할 주문번호 `pgOrderId`, 결제 기한 `expiresAt`을 담는다.
PG에 같은 승인 요청을 다시 보낼 때 사용할 중복 처리 방지 키(`pgApprovalIdempotencyKey`, 멱등키)는 서버에만 보관한다.

주문과 연결된 결제를 만드는 기능이며, 
아직 Toss에 결제 승인을 요청하는 단계는 아니다. 
근거 규칙은 PAY-UC-001~010과 Payment 생성 규칙이다.

## 참고 문서

- D6: `.agents/infos/domain/order/usecase.md` — ORD-UC-028, ORD-UC-029
- D1: `.agents/infos/domain/payment/usecase.md`
- D2: `.agents/infos/domain/payment/aggregate-root.md`
- D3: `.agents/infos/domain/payment/internal-object.md`
- T1: `.agents/infos/testing/test.md`
- A5: `.agents/infos/architecture/convention/persist/Repository.md`
- A3: `.agents/infos/architecture/convention/application/application.md`
- A9: `.agents/infos/architecture/convention/config/Properties.md`
- A10: `.agents/infos/architecture/exception.md`
- A6: `.agents/infos/architecture/convention/presentation/Controller.md`

## 핵심 구현 및 검증 규칙

각 SubTask는 하나의 커밋으로 묶는다. 먼저 기대하는 동작을 테스트로 작성하고, 그 테스트를 통과하는 코드를 만든 뒤 읽기 쉽게 정리한다. 이를 테스트 주도 개발(TDD)이라고 한다. 이미 구현되어 수정할 필요가 없는 계층은 새로 만들지 않는다.

데이터를 주고받는 경계마다 필요한 값만 담은 전달용 객체(DTO)를 사용한다. 예를 들어 사용자에게 받은 HTTP 요청, 내부 기능에 전달할 Command, Toss에 보낼 요청은 서로 다른 타입으로 만든다. 사용자 객체 전체나 데이터베이스 조회 기능을 다른 모듈에 넘기는 대신, 필요한 값과 결과를 공개 API로 전달한다.

기존 JPA 도메인 모델은 재사용한다. 이번 작업 때문에 프로젝트 전체의 저장 구조를 다시 나누지는 않는다. 업무상 거부 사유는 기존 `BusinessException`과 모듈별 오류 코드로 표현한다. 예를 들어 없는 결제를 조회하면 결제 모듈의 오류 코드로 응답한다.

실행기가 부모 브랜치 `v1/feat/payment-api`에서 작업 브랜치를 준비한다. 먼저 끝나야 하는 Task는 `depends_on`에 적혀 있으며, 그 결과가 부모 브랜치에 반영된 다음 후속 Task를 시작한다.

각 Task는 관련 테스트와 `./gradlew build`를 통과해야 한다. 실제 저장·잠금·전체 취소 동작은 MySQL을 띄우는 Testcontainers로 확인한다. PG 연동은 실제 결제 대신 테스트용 HTTP 서버로 확인한다. 실행하지 못한 검증은 성공으로 기록하지 않는다. 저장 구조를 바꿔야 하면 기존 SQL 파일을 고치지 않고, 다음 미사용 버전의 Flyway 파일을 추가한다.

## SUB-TASK-001. Domain 계층: 생성 불변식 회귀 검증

### 참고 문서

D1, D2, D3, T1

### 변경 대상

- `src/test/java/com/ecommerce/project/payment/internal/domain/PaymentTest.java`

### 자세한 설명

새 결제 객체가 처음 만들어질 때부터 잘못된 값을 가질 수 없도록 기존 `Payment.of()`의 검증을 확인한다.
객체가 항상 지켜야 하는 조건을 불변식이라고 한다.

예를 들어 금액 `0`은 허용하지만 `-1`은 거부한다.
생성 시각이 10시라면 만료 시각은 10시보다 뒤여야 한다.
필수 PG 식별자가 없거나 정해진 길이를 넘으면 거부하고, 
정상 생성된 결제는 `READY`로 시작한다. 
생성 후 주문·금액·PG 주문번호·멱등키·기한을 바꿀 수 없는지도 확인한다.

이미 충분한 테스트가 있으면 같은 테스트와 의미 없는 Domain 커밋을 더 만들지 않고, 
Application SubTask에 확인 결과를 남긴다.

### Commit

- `test: 결제 생성 불변식 검증 보완`

## SUB-TASK-002. Persist 계층: 주문별 완료 결제 확인

### 참고 문서

D1, A5, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/persist/PaymentRepository.java`
- `src/test/java/com/ecommerce/project/payment/internal/persist/PaymentRepositoryTest.java`

### 자세한 설명

Payment 모듈이 “주문 100에 이미 성공한 결제가 있는가?”를 데이터베이스에 물어볼 수 있게 한다. 
주문 ID와 성공 상태(`DONE`)로 조회한다.

같은 주문에 결제 이력은 여러 개 저장할 수 있다. 
하지만 이미 성공한 결제가 있다면 새 결제를 만들 수 없다. 
다른 주문의 성공 이력까지 잘못 포함하지 않는지,
PG 주문번호와 멱등키가 서로 다른 결제에서 겹치면 DB가 거부하는지 실제 MySQL로 확인한다.

조회 직후 다른 요청이 결제를 완료하는 경우도 고려한다. 
결제 생성과 성공 반영이 같은 주문 잠금을 사용해, 성공 여부 확인과 새 결제 저장 사이에 결과가 엇갈리지 않게 한다.

### Commit

- `feat: 주문별 결제 완료 이력 조회 구현`

## SUB-TASK-003. Application·Config 계층: 결제 생성 유스케이스

### 참고 문서

D1, D2, D6, A3, A9, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/usecase/CreatePaymentUseCase.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/command/CreatePaymentCommand.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/result/CreatePaymentResult.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/CreatePaymentUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/config/PaymentConfig.java`
- `src/main/java/com/ecommerce/project/payment/internal/config/PaymentProperties.java`
- `src/main/java/com/ecommerce/project/payment/internal/exception/PaymentException.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/CreatePaymentUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/payment/CreatePaymentIntegrationTest.java`

### 자세한 설명

결제 생성 기능이 User와 Order의 공개 API를 호출해 요청을 확인하고 새 결제를 저장한다. 처리 순서는 다음과 같다.

1. 요청한 사용자가 정상 구매자인지 확인한다.
2. 주문을 잠근 상태로 읽고 본인 주문인지 확인한다.
3. 주문이 `READY`인지 확인한다. ORD-UC-028에 따라 이 상태로 모든 상품의 예약이 유지됨을 확인하며 Inventory를 다시 조회하지 않는다. 
4. 요청 금액과 주문 총액 일치, 남은 기한, 성공 결제 없음도 확인한다.
5. 결제마다 다른 PG 주문번호와 멱등키를 UUID로 만든다.
6. 현재 시각과 주문의 만료 시각으로 `Payment.of()`를 호출하고 저장한다.

예를 들어 총액이 `30000`인 주문에 `29000`으로 요청하면 새 결제를 만들지 않는다. 결제 기한은 주문 기한과 같게 하고 별도 유효 시간을 추가하지 않는다. 시간 테스트가 가능하도록 시계를 뜻하는 `Clock`을 주입한다. 식별자 중복 저장은 구분 가능한 저장 오류로 처리한다.

현재 판매자 기능에서 `sellerId`를 받는 방식처럼 `buyerId`를 입력으로 받는다. 실제 로그인·세션과 연결하는 작업은 별도 사용자 기능 범위임을 명시한다.

### Commit

- `feat: 결제 생성 유스케이스 구현`

## SUB-TASK-004. Presentation 계층: 결제 생성 HTTP API

### 참고 문서

D1, A6, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/presentation/controller/CreatePaymentController.java`
- `src/main/java/com/ecommerce/project/payment/internal/presentation/request/CreatePaymentReq.java`
- `src/main/java/com/ecommerce/project/payment/internal/presentation/response/CreatePaymentRes.java`
- `src/test/java/com/ecommerce/project/payment/internal/presentation/controller/CreatePaymentControllerTest.java`

### 자세한 설명

HTTP 요청을 받는 Controller가 입력을 검사하고, 내부 결제 생성 기능에 전달할 `Command`로 바꾼다. 내부 실행 결과인 `Result`를 받아 사용자용 응답으로 바꾼다.

| 요청 결과 | HTTP 응답 |
|---|---|
| 새 결제 생성 | `201` |
| 필수값 누락·0 이하 ID·음수 금액 | `400` |
| 구매자 권한 없음·다른 사람의 주문 | `403` |
| 주문 없음 | `404` |
| 주문 상태·금액 불일치 또는 이미 결제 완료 | `409` |

각 경우를 HTTP 테스트로 확인한다. 서버 내부 승인 멱등키는 사용자 응답이나 일반 로그에 넣지 않는다.

### Commit

- `feat: 결제 생성 HTTP 진입점 구현`

## 주문 상태와 예약 보장

D6의 ORD-UC-028에 따라 결제 생성은 Order 공개 API가 반환한 `READY` 상태로 예약 유지 조건을 확인한다. PAY-UC-003, 005를 없애는 것이 아니라, Order가 보장하는 상태로 해당 조건을 확인하는 것이다.

예를 들어 주문 취소가 먼저 커밋되면 결제 생성은 `CANCELLED`를 확인해 거부한다. 반대로 결제 생성이 먼저 주문을 잠그면 취소 요청은 그 저장 작업이 끝날 때까지 기다린다. 같은 주문 잠금과 재검증을 사용하고, 예약을 따로 읽는 조회 API는 추가하지 않는다.

## 최종 검증 조건

- 정상 구매자의 준비된 주문에는 결제가 생성되고, 권한·소유자·예약·금액·기한·기완료 조건을 위반하면 생성되지 않는다(PAY-UC-001~010).
- 결제 생성과 성공 반영이 동시에 실행되어도 이미 성공한 주문에 새 결제를 만들지 않는다.
- 고정된 Clock으로 시각 경계를 검증하고 HTTP 응답 테스트가 통과한다.
- 예약 확인용 Inventory 조회를 추가하지 않고 Order의 READY 상태로 예약 유지 조건을 판단한다.
