# 결제 재시도 API 구현 계획

## 작업 정보

- task_id: TASK-007
- depends_on: [TASK-005]
- branch_name: v1/feat/payment-api-task-007
- worktree: .worktree/01a2ad0d-1a7f-7ef2-88b5-081e4e2530c3/task-007

## 목적

구매자가 종료된 결제 대신 새 결제를 만들고 싶을 때, 주문과 예약이 여전히 유효한지 확인한 뒤 새 결제 번호를 발급한다.

## 작업 범위

사용자가 `POST /payments/{paymentId}/retry`에 `buyerId`를 보낸다. 예를 들어 종료된 결제 `500`을 대상으로 요청하면 조건을 확인해 새 결제 `501`을 만들고 HTTP `201`을 반환한다.

응답에는 새 `paymentId`, `pgOrderId`, `amount`, `expiresAt`을 담는다. 원래 결제 이력은 보존한다. 같은 결제의 결과를 다시 확인하는 복구와, 새 결제를 만드는 재시도는 다른 기능이다. 근거 규칙은 PAY-UC-045~051이다.

## 참고 문서

- D6: `.agents/infos/domain/order/usecase.md` — ORD-UC-028, ORD-UC-029
- D1: `.agents/infos/domain/payment/usecase.md`
- A5: `.agents/infos/architecture/convention/persist/Repository.md`
- T1: `.agents/infos/testing/test.md`
- D2: `.agents/infos/domain/payment/aggregate-root.md`
- A3: `.agents/infos/architecture/convention/application/application.md`
- A10: `.agents/infos/architecture/exception.md`
- A6: `.agents/infos/architecture/convention/presentation/Controller.md`

## 핵심 구현 및 검증 규칙

각 SubTask는 하나의 커밋으로 묶는다. 먼저 기대하는 동작을 테스트로 작성하고, 그 테스트를 통과하는 코드를 만든 뒤 읽기 쉽게 정리한다. 이를 테스트 주도 개발(TDD)이라고 한다. 이미 구현되어 수정할 필요가 없는 계층은 새로 만들지 않는다.

데이터를 주고받는 경계마다 필요한 값만 담은 전달용 객체(DTO)를 사용한다. 예를 들어 사용자에게 받은 HTTP 요청, 내부 기능에 전달할 Command, Toss에 보낼 요청은 서로 다른 타입으로 만든다. 사용자 객체 전체나 데이터베이스 조회 기능을 다른 모듈에 넘기는 대신, 필요한 값과 결과를 공개 API로 전달한다.

기존 JPA 도메인 모델은 재사용한다. 이번 작업 때문에 프로젝트 전체의 저장 구조를 다시 나누지는 않는다. 업무상 거부 사유는 기존 `BusinessException`과 모듈별 오류 코드로 표현한다. 예를 들어 없는 결제를 조회하면 결제 모듈의 오류 코드로 응답한다.

실행기가 부모 브랜치 `v1/feat/payment-api`에서 작업 브랜치를 준비한다. 먼저 끝나야 하는 Task는 `depends_on`에 적혀 있으며, 그 결과가 부모 브랜치에 반영된 다음 후속 Task를 시작한다.

각 Task는 관련 테스트와 `./gradlew build`를 통과해야 한다. 실제 저장·잠금·전체 취소 동작은 MySQL을 띄우는 Testcontainers로 확인한다. PG 연동은 실제 결제 대신 테스트용 HTTP 서버로 확인한다. 실행하지 못한 검증은 성공으로 기록하지 않는다. 저장 구조를 바꿔야 하면 기존 SQL 파일을 고치지 않고, 다음 미사용 버전의 Flyway 파일을 추가한다.

## SUB-TASK-001. Persist 계층: 재시도 원본 및 형제 결제 조회

### 참고 문서

D1, A5, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/persist/PaymentRepository.java`
- `src/test/java/com/ecommerce/project/payment/internal/persist/PaymentRepositoryTest.java`

### 자세한 설명

Payment 모듈이 재시도 대상 결제와 같은 주문에 연결된 다른 결제들을 확인할 수 있게 한다. 기존 주문별 조회·잠금 기능을 먼저 사용하고, 부족할 때만 성공(`DONE`)·진행 중(`IN_PROGRESS`)·미확정(`UNKNOWN`) 조회를 보완한다.

예를 들어 결제 `500`의 주문이 `100`이라면 주문 `100`의 성공 결제가 이미 있는지도 함께 확인한다. 같은 정보를 읽는 조회 메서드를 중복으로 만들지 않는다.

새 결제를 저장한 뒤에도 원래 결제의 이력과 `pgPaymentKey`가 바뀌지 않는지 실제 DB로 확인한다.

### Commit

- `feat: 결제 재시도 이력 조회 보완`

## SUB-TASK-002. Application 계층: 새 결제 생성 유스케이스

### 참고 문서

D1, D2, D6, A3, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/usecase/RetryPaymentUseCase.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/command/RetryPaymentCommand.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/result/RetryPaymentResult.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/RetryPaymentUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/CreatePaymentUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/RetryPaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/RetryPaymentIntegrationTest.java`

### 자세한 설명

재시도 기능이 구매자 권한과 주문 소유자를 확인하고, 주문과 결제를 잠근 상태로 다음 조건을 검사한다.

| 확인 대상 | 재시도에 필요한 조건 |
|---|---|
| 기존 결제 | 만료(`EXPIRED`) 또는 최종 실패(`ABORTED`) |
| 주문 | 준비 상태(`READY`)이고 기한이 남아 있음 |
| 예약 유지 여부 | 주문의 `READY` 상태로 모든 항목의 `RESERVED` 유지를 확인(ORD-UC-028) |
| 같은 주문의 성공 이력 | 성공한 결제(`DONE`)가 없음 |

모두 만족하면 새 PG 주문번호와 새 승인 멱등키로 준비 상태의 결제를 만든다. 기존 결제는 수정하지 않는다. 금액 등 생성 시 공통으로 확인하는 부분은 필요한 만큼만 결제 생성 기능과 공유한다.

예를 들어 기존 결제가 `ABORTED`여도 최종 실패 처리로 주문이 이미 `CANCELLED`이고 예약이 `RELEASED`라면 재시도를 거부한다(PAY-UC-064). 만료 처리로 주문까지 `EXPIRED`가 된 경우도 같다. 재시도를 위해 주문이나 예약을 되살리지는 않는다.

새 결제가 나중에 성공하면 TASK-004의 ApprovePaymentUseCaseImpl.applyResult()로 기존 주문의 예약을 확정한다.

### Commit

- `feat: 결제 이력을 보존하는 재시도 유스케이스 구현`

## SUB-TASK-003. Presentation 계층: 결제 재시도 HTTP API

### 참고 문서

D1, A6, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/presentation/controller/RetryPaymentController.java`
- `src/main/java/com/ecommerce/project/payment/internal/presentation/request/RetryPaymentReq.java`
- `src/main/java/com/ecommerce/project/payment/internal/presentation/response/RetryPaymentRes.java`
- `src/test/java/com/ecommerce/project/payment/internal/presentation/controller/RetryPaymentControllerTest.java`

### 자세한 설명

Controller가 원래 결제 ID와 구매자 ID를 받아 새 결제 생성 결과를 사용자에게 반환한다. 요청자가 금액을 새 값으로 덮어쓰지 못하게 하고 주문 총액을 사용한다.

| 처리 결과 | HTTP 응답 |
|---|---|
| 새 결제 생성 | `201` |
| 원래 결제 없음 | `404` |
| 권한 없음·다른 사람의 주문 | `403` |
| 원래 결제가 아직 진행 중이거나 이미 성공함 | `409` |
| 주문·예약이 종료됨, 성공 이력이 있음, 기한이 지남 | `409` |

예를 들어 성공 응답에는 결제 `501`의 새 식별자를 담지만, 서버에서만 쓰는 승인 멱등키는 담지 않는다. 각 응답을 HTTP 테스트로 확인한다.

### Commit

- `feat: 결제 재시도 HTTP API 구현`

## 주문 상태와 예약 보장

D6의 ORD-UC-028에 따라 Order 공개 API의 `READY` 상태로 모든 예약이 유지됨을 확인한다. PAY-UC-046의 예약 조건도 이 보장을 통해 확인하며, 재시도 기능이 Inventory에 예약 목록을 다시 요청하지 않는다.

ORD-UC-029에 따라 취소·만료가 이미 끝난 주문은 예약도 함께 해제되어 있다. 그런 주문은 상태 검사에서 거부하며, 종료된 주문이나 예약을 재시도를 위해 다시 열지 않는다. 원래 결제의 종료 상태만으로 새 결제를 허용하지 않는다.

## 최종 검증 조건

- 성공 시 새 결제 ID·PG 주문번호·멱등키를 발급하고 원래 결제의 모든 필드는 유지한다.
- 원래 결제가 READY·IN_PROGRESS·UNKNOWN·DONE이면 거부하고, 주문이나 예약이 종료된 경우도 거부한다.
- 새 결제가 성공하면 기존 주문의 예약을 한 번만 확정한다.
- 재시도의 예약 유지 조건은 READY로 확인하고, 취소·만료된 주문은 새 결제를 만들기 전에 거부한다.
