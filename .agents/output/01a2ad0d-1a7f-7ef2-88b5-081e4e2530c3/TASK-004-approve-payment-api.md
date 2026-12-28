# 결제 승인 API 구현 계획

## 작업 정보

- task_id: TASK-004
- depends_on: [TASK-003]
- branch_name: v1/feat/payment-api-task-004
- worktree: .worktree/01a2ad0d-1a7f-7ef2-88b5-081e4e2530c3/task-004

## 목적

구매자의 승인 요청을 받아 PG 계약을 통해 결과를 전달받고, 
결제·주문·재고를 함께 변경하는 흐름을 구현한다. 
Infra는 계약만 정의하고 실제 Toss 통신 구현은 미룬다.

## 작업 범위

사용자가 `POST /payments/{paymentId}/approve`에 `buyerId`, `pgPaymentKey`를 전달하는 HTTP 진입점과 내부 승인 처리 흐름을 구현한다. 
최종 결과를 받으면 200, 진행 중이거나 결과를 모르면 202를 반환한다.

Application은 PgClient 인터페이스를 통해 승인 결과를 받는다. 
Infra에서는 이 인터페이스와 승인·조회 입력/결과 모델만 정한다. 
실제 Toss 승인·조회 구현, HTTP 인증·직렬화, 연결 설정과 통신 테스트는 이번 범위에서 제외한다.

예를 들어 결제 500을 테스트할 때 PgClient 테스트 대역이 성공·최종 실패·미확정 결과를 반환하게 하여 DB 상태 변화를 검증한다. 
PG 통신 전후의 순서는 ApprovePaymentUseCaseFacade, 상태 검증·변경은 ApprovePaymentUseCaseImpl이 담당한다.

PgClient 테스트 대역은 테스트 소스의 Mock 또는 테스트 전용 Bean으로만 제공한다. 
운영 코드에 가짜 성공 응답이나 임시 Toss 구현체를 추가하지 않는다. 
실제 PG 연동과 운영 환경 전체 기동은 해당 구현이 준비된 뒤 검증하며 이번 Task의 완료로 주장하지 않는다. 
PAY-UC-011~031, 063~064를 적용하고, PAY-UC-032의 PG별 구현체는 후속 연동 작업으로 남긴다.

## 참고 문서

- D6: `.agents/infos/domain/order/usecase.md` — ORD-UC-028, ORD-UC-029
- D1: `.agents/infos/domain/payment/usecase.md`
- D3: `.agents/infos/domain/payment/internal-object.md`
- A5: `.agents/infos/architecture/convention/persist/Repository.md`
- T1: `.agents/infos/testing/test.md`
- A8: `.agents/infos/architecture/convention/infra/Client.md`
- D2: `.agents/infos/domain/payment/aggregate-root.md`
- A3: `.agents/infos/architecture/convention/application/application.md`
- A4: `.agents/infos/architecture/convention/application/UseCaseFacade.md`
- A10: `.agents/infos/architecture/exception.md`
- A6: `.agents/infos/architecture/convention/presentation/Controller.md`

## 핵심 구현 및 검증 규칙

각 SubTask는 하나의 커밋으로 묶는다. 먼저 기대하는 동작을 테스트로 작성하고, 그 테스트를 통과하는 코드를 만든 뒤 읽기 쉽게 정리한다. 이를 테스트 주도 개발(TDD)이라고 한다. 이미 구현되어 수정할 필요가 없는 계층은 새로 만들지 않는다.

데이터를 주고받는 경계마다 필요한 값만 담은 전달용 객체(DTO)를 사용한다. 예를 들어 사용자에게 받은 HTTP 요청, 내부 기능에 전달할 Command, PgClient에 전달할 요청은 서로 다른 타입으로 만든다. 사용자 객체 전체나 데이터베이스 조회 기능을 다른 모듈에 넘기는 대신, 필요한 값과 결과를 공개 API로 전달한다.

기존 JPA 도메인 모델은 재사용한다. 이번 작업 때문에 프로젝트 전체의 저장 구조를 다시 나누지는 않는다. 업무상 거부 사유는 기존 `BusinessException`과 모듈별 오류 코드로 표현한다. 예를 들어 없는 결제를 조회하면 결제 모듈의 오류 코드로 응답한다.

실행기가 부모 브랜치 `v1/feat/payment-api`에서 작업 브랜치를 준비한다. 먼저 끝나야 하는 Task는 `depends_on`에 적혀 있으며, 그 결과가 부모 브랜치에 반영된 다음 후속 Task를 시작한다.

각 Task는 관련 테스트와 `./gradlew build`를 통과해야 한다. 실제 저장·잠금·전체 취소 동작은 MySQL을 띄우는 Testcontainers로 확인한다. PG 결과에 따른 흐름은 PgClient 테스트 대역으로 확인한다. 실제 HTTP 연동 검증은 이번 범위에서 제외한다. 실행하지 못한 검증은 성공으로 기록하지 않는다. 저장 구조를 바꿔야 하면 기존 SQL 파일을 고치지 않고, 다음 미사용 버전의 Flyway 파일을 추가한다.

## 승인 메서드의 책임과 호출 순서

Facade의 `execute(command)`가 전체 순서를 조정하고, 검증·상태 변경·결과 반영 메서드는 모두 ApprovePaymentUseCaseImpl에 둔다(PAY-UC-029, 030). 별도의 결과 반영 클래스를 추가하지 않는다.

| 위치 | 계획한 메서드 | 역할 |
|---|---|---|
| Facade | `execute(command)` | 승인 시작 → PgClient 호출 → 결과 반영 순서 조정 |
| Impl | `startApproval(command)` | 권한·주문·결제 검증 후 IN_PROGRESS와 결제 키를 저장하고 커밋 |
| Impl | `applyResult(processingResult, pgResult)` | 결과 검증 후 결제·주문·재고 변경을 한 트랜잭션으로 반영 |
| Impl | `markUnknown(processingResult)` | 결과가 불명확하면 별도 트랜잭션에서 UNKNOWN 반영 |

세부 검증과 성공·실패 분기는 Impl의 의미 있는 private 메서드로 나눈다. 성공·실패 SubTask를 나누는 것은 같은 클래스의 기능을 단계적으로 구현한다는 뜻이며, 별도 클래스로 분리한다는 뜻은 아니다.

Facade에는 전체 트랜잭션을 걸지 않는다. Impl의 public 메서드는 Facade가 Spring 프록시를 통해 호출하며, PG 호출 전 저장과 PG 결과 반영이 서로 다른 트랜잭션으로 실행되게 한다. applyResult 내부의 검증·성공/실패 분기는 동일한 결과 반영 트랜잭션 안에서 수행한다.

## SubTask 수행 순서

아래 12개 SubTask는 커밋 단위다. Infra는 인터페이스와 입력·결과 계약만 정의한다. 각 구현 SubTask에서는 PgClient 테스트 대역을 사용하고, 마지막 통합 검증에서는 실제 MySQL을 연결해 저장 시점과 결과 반영을 확인한다.

| SubTask | 작업 |
|---|---|
| 001 | Persist 계층: 승인 대상 결제 조회와 잠금 |
| 002 | Application 계층: 승인 입력과 결과 계약 |
| 003 | Infra 계층: PG 승인·조회 인터페이스와 입력·결과 계약 |
| 004 | Application 계층: 승인 시작 검증과 상태 저장 |
| 005 | Application 계층: PG 결과 대조와 중복 반영 방지 |
| 006 | Application 계층: 결제 승인 성공 결과 반영 |
| 007 | Application 계층: 결제 승인 최종 실패 결과 반영 |
| 008 | Application 계층: 승인 결과 미확정 처리 |
| 009 | Application 계층: Facade 조합과 로컬 반영 실패 기록 |
| 010 | Presentation 계층: 승인 요청·응답 모델 |
| 011 | Presentation 계층: 승인 Controller와 HTTP 응답 |
| 012 | Application·Persist 통합: 트랜잭션 경계와 동시 승인 검증 |

같은 Impl·오류 코드·테스트 파일을 순서대로 보완한다. 실제 Toss 통신 구현과 설정 파일은 만들지 않는다. Task 번호와 의존 관계는 유지한다.

## SUB-TASK-001. Persist 계층: 승인 대상 결제 조회와 잠금

### 참고 문서

D1, D3, A5, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/persist/PaymentRepository.java`
- `src/test/java/com/ecommerce/project/payment/internal/persist/PaymentRepositoryTest.java`

### 자세한 설명

결제 모듈이 결제 ID로 해당 주문 ID를 알아내고, 주문을 먼저 잠근 뒤 결제를 잠금 조회할 수 있게 한다. 
같은 주문의 다른 결제 상태도 확인할 수 있도록 기존 조회를 보완한다.

예를 들어 결제 500과 501이 주문 100의 결제라면, 한 결제만 보지 않고 같은 주문의 진행·완료 이력도 확인할 수 있어야 한다. 
조회 자체와 업무상 승인 허용 여부 판단은 구분하며, 판단은 Application 계층에서 수행한다.

여러 데이터를 함께 바꾸는 결제 흐름은 Order → Payment ID 오름차순 → Inventory ID 오름차순으로 잠근다. 
이 SubTask에서는 Payment 조회와 잠금만 구현하고 실제 MySQL로 조회 범위·미존재·동일 결제 동시 변경을 검증한다.
전체 흐름의 잠금과 트랜잭션 검증은 SUB-TASK-012에서 연결한다.

### Commit

- `feat: 결제 승인 대상 잠금 조회 구현`

## SUB-TASK-002. Application 계층: 승인 입력과 결과 계약

### 참고 문서

D1, D2, A3, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/usecase/ApprovePaymentUseCase.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/command/ApprovePaymentCommand.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/result/ApprovePaymentResult.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/result/PaymentProcessingResult.java`

### 자세한 설명

HTTP 진입점이 결제 승인 기능에 전달할 입력과, 승인 기능이 반환할 결과를 정한다. 
입력은 결제 ID, 구매자 ID, PG 결제 키다. 
금액과 PG 주문번호·승인 멱등키는 요청자가 바꾸지 못하도록 저장된 결제에서 가져온다.

예를 들어 `paymentId=500`, `buyerId=10`, `pgPaymentKey=key-500`을 전달하면 내부 실행 결과에는 현재 결제 상태를 담는다. 
승인 전후 단계 사이에 전달할 값도 필요한 식별자·금액·키만 담은 불변 값으로 표현한다.

내부 계약은 Command/Result를 사용한다. 
HTTP 요청·응답 객체, PG 원본 JSON, Payment Entity 자체를 입력이나 결과로 돌려주지 않는다. 
이 SubTask는 계약을 정하고 실제 승인 흐름은 뒤의 SubTask에서 구현한다.

### Commit

- `feat: 결제 승인 유스케이스 입력과 결과 계약 정의`

## SUB-TASK-003. Infra 계층: PG 승인·조회 인터페이스와 입력·결과 계약

### 참고 문서

D1, A8

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/infra/client/PgClient.java`
- `src/main/java/com/ecommerce/project/payment/internal/infra/request/PgApprovalReq.java`
- `src/main/java/com/ecommerce/project/payment/internal/infra/response/PgPaymentRes.java`

### 자세한 설명

Application이 PG에 “이 결제를 승인해 달라” 또는 “현재 상태를 알려 달라”고 요청할 인터페이스 PgClient를 정의한다. 승인·조회 시 필요한 값과 결과로 받을 값을 정한다.

| 구분 | 전달하거나 받는 값 |
|---|---|
| 승인 입력 | 저장된 결제 키, PG 주문번호, 금액, 승인 멱등키 |
| 조회 입력 | 결제 키 또는 PG 주문번호 |
| 결과 | 결제 키, PG 주문번호, 금액, 성공·최종 실패·만료·처리 중·결과 불명확 구분과 필요한 PG 원본 상태 |

예를 들어 결제 500의 30000원 승인 요청에 성공 결과를 받았어도 식별자·금액이 저장된 값과 같은지는 Application이 확인한다.
결과를 알 수 없는 경우를 최종 실패와 구분한다는 약속도 정의한다.

이번에는 PgClient, PgApprovalReq, PgPaymentRes 계약만 만든다. 
실제 HTTP 호출·인증·JSON 변환·Toss 구현체·연결 설정은 구현하지 않는다. 
구체적인 외부 형식은 후속 PG 연동에서 Infra 구현체가 담당한다. 
계약 타입은 Payment Entity나 HTTP 요청·응답 타입과 구분한다.

### Commit

- `feat: PG 승인 조회 인터페이스와 입력 결과 계약 정의`

## SUB-TASK-004. Application 계층: 승인 시작 검증과 상태 저장

### 참고 문서

D1, D2, D3, D6, A3, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/result/PaymentProcessingResult.java`
- `src/main/java/com/ecommerce/project/payment/internal/exception/PaymentException.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseTest.java`

### 자세한 설명

구매자 권한과 주문 소유자를 확인한 뒤, 주문과 결제를 잠근 상태로 승인 시작 조건을 확인한다. 
주문은 READY이고 기한이 남아 있어야 하며, 금액·현재 결제 상태·같은 주문의 결제 이력도 검증한다. 
READY가 모든 예약의 RESERVED 유지를 보장하므로 Inventory 예약을 다시 조회하지 않는다.

정상 요청이면 기존 `Payment.startApproval()`로 READY에서 IN_PROGRESS로 바꾸고 PG 결제 키를 한 번 저장한다. 
이 단계는 하나의 트랜잭션으로 커밋하며, 여기서 PG에 통신하지 않는다.

예를 들어 같은 결제에 두 요청이 오면 첫 요청만 승인 시작을 수행한다. 
같은 키의 이미 진행 중인 요청은 현재 상태를 반환하고, 다른 키로 바꾸려는 요청은 거부한다.
이미 최종 결과가 있으면 인증·소유자·키를 확인한 뒤 기존 결과를 반환할 수 있게 한다.

기존 계획의 추가 정책 제안도 유지한다. 
같은 주문의 다른 결제가 IN_PROGRESS/UNKNOWN이면 새 승인 시작을 409로 거부하며, 복수 READY 생성은 허용한다. 
이는 이번 분해로 새로 추가한 정책이 아니다. 권한·소유자·미존재·기한·중복 시작 분기를 단위 테스트한다.

### Commit

- `feat: 결제 승인 시작 검증과 상태 저장 구현`

## SUB-TASK-005. Application 계층: PG 결과 대조와 중복 반영 방지

### 참고 문서

D1, D2, D3, A3, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/exception/PaymentException.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseTest.java`

### 자세한 설명

PG 결과를 저장된 결제와 대조하는 공통 처리를 만든다. 
결과 반영 직전에 Order와 Payment를 정해진 순서로 잠그고, 결제 키·PG 주문번호·금액·현재 상태를 다시 확인한다.

예를 들어 저장된 금액이 30000원인데 PG 응답이 29000원이면 성공 처리를 진행하지 않는다. 
데이터 불일치 오류로 남기고 결제를 DONE으로 바꾸지 않는다.

이미 같은 최종 결과를 반영했다면 주문·재고 처리를 반복하지 않는다. 
서로 충돌하는 최종 결과는 상태 불일치 오류로 처리한다. 
동일 Impl 안의 성공·실패 변경은 SUB-TASK-006, SUB-TASK-007에서 이 공통 검증을 사용한다. 
식별자·금액 불일치와 동일 결과 재전달을 단위 테스트한다.

### Commit

- `feat: PG 결과 정합성 검증과 중복 반영 방지 구현`

## SUB-TASK-006. Application 계층: 결제 승인 성공 결과 반영

### 참고 문서

D1, D2, D3, D6, A3, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/ApprovePaymentIntegrationTest.java`

### 자세한 설명

PG가 승인 성공을 확인하면 공통 결과 검증을 거친 뒤 다음 세 변경을 하나의 트랜잭션으로 실행한다.

1. Payment를 DONE으로 변경한다.
2. Order 공개 API로 주문을 PAID로 변경한다.
3. Inventory 공개 API로 해당 주문의 예약을 모두 CONFIRMED로 확정한다.

예를 들어 두 재고 중 두 번째 확정이 실패하면 결제·주문·첫 번째 재고 변경까지 모두 롤백한다. 
PG 성공까지 실패로 바꾸지 않으며, 이미 성공한 결제의 재고를 다시 차감하지 않는다.

성공 흐름과 각 후속 단계 실패를 검증한다. 
실제 DB 통합 테스트로 전체 저장·롤백을 확인하고, 다른 모듈의 Entity나 Repository를 직접 참조하지 않는다. 
이후 복구·만료의 Facade도 PG 결과를 확인한 뒤 ApprovePaymentUseCaseImpl의 결과 반영 메서드를 호출한다. 승인 시작이나 PG 승인 요청을 다시 실행하지 않는다.

### Commit

- `feat: 결제 성공과 주문 재고의 원자적 반영 구현`

## SUB-TASK-007. Application 계층: 결제 승인 최종 실패 결과 반영

### 참고 문서

D1, D2, D3, D6, A3, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/ApprovePaymentIntegrationTest.java`

### 자세한 설명

PG가 최종 실패를 확인한 경우에만 다음 변경을 하나의 트랜잭션으로 실행한다.

1. Payment를 ABORTED로 변경한다.
2. Order 공개 API로 주문을 CANCELLED로 변경한다.
3. Inventory 공개 API로 해당 주문의 예약을 모두 RELEASED로 해제한다.

예를 들어 주문 취소 또는 예약 해제 중 하나가 실패하면 결과 반영 전체를 롤백한다. 주문 READY와 모든 RESERVED 예약이 함께 복원되는지 실제 DB로 확인한다. 최종 실패 결과가 다시 전달되어도 전체 예약을 재해제하지 않는다.

시간 초과·5xx·로컬 저장 오류는 PG가 확인한 최종 실패와 구분하고 이 경로에 넣지 않는다. 로그를 남길 책임과 로컬 실패 응답 처리는 SUB-TASK-009에서 조합한다.

### Commit

- `feat: 결제 최종 실패와 주문 예약의 원자적 반영 구현`

## SUB-TASK-008. Application 계층: 승인 결과 미확정 처리

### 참고 문서

D1, D2, D3, D6, A3, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/result/ApprovePaymentResult.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/ApprovePaymentIntegrationTest.java`

### 자세한 설명

PG 응답을 받지 못해 최종 결과를 알 수 없는 결제는 실패로 종료하지 않는다. 
별도 저장 단계에서 결제를 잠그고, 아직 IN_PROGRESS이면 기존 `Payment.markUnknown()`으로 UNKNOWN으로 변경한다. 
이미 최종 결과가 저장되었다면 그 결과를 유지한다.

예를 들어 Toss가 승인했지만 응답만 유실된 경우, 주문은 READY이고 모든 재고 예약은 RESERVED로 유지해야 한다. 
승인에 사용한 결제 키·PG 주문번호·금액·멱등키도 바꾸지 않는다.

이미 UNKNOWN인 상태의 반복 처리, 다른 실행이 먼저 최종 결과를 저장한 경우, 주문·예약 보존을 검증한다. 
PG가 처리 중이라고 응답한 경우도 최종 실패로 바꾸지 않고 진행 중 결과를 전달한다. 
자동 조회와 승인 재호출은 TASK-005의 복구 기능이 담당한다.

### Commit

- `feat: 결제 승인 결과 미확정 상태 처리 구현`

## SUB-TASK-009. Application 계층: Facade 조합과 로컬 반영 실패 기록

### 참고 문서

D1, A3, A4, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseFacade.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/ApprovePaymentIntegrationTest.java`

### 자세한 설명

준비한 단계들을 실제 승인 유스케이스로 연결한다. 
Facade가 승인 시작 저장·커밋 → 트랜잭션 없는 PgClient 호출 → 별도 결과 반영 순서로 실행한다. 
이미 처리 중이거나 최종 결과가 있는 요청은 불필요하게 PG를 다시 호출하지 않는다.

Facade에 전체 트랜잭션을 걸지 않는다. 
저장 단계는 ApprovePaymentUseCaseImpl의 Spring 프록시를 거쳐 호출해 커밋과 롤백이 실제로 나뉘도록 한다. 
Facade는 순서 조정과 기술적 예외 기록을 담당하고, 도메인 조건·저장소 조회·HTTP 응답 변환을 넣지 않는다.

예를 들어 PG에서는 성공했지만 재고 확정에서 예외가 나면, 
결과 반영 롤백이 끝난 뒤 paymentId·orderId·pgOrderId·pgPaymentKey·PG 상태·실패 단계를 ERROR 로그로 기록한다. 
결제를 ABORTED로 바꾸거나 승인 요청부터 다시 실행하지 않는다. 
실패 단계와 식별자는 내부 단계 결과로 전달해 Facade가 Repository를 다시 조회하지 않게 한다.

PgClient 테스트 대역을 사용한 단위 테스트로 단계 호출 순서·조기 반환·오류 분류를 확인하고, 
로컬 반영 실패의 로그 항목과 민감한 비밀키 미노출을 검증한다.

### Commit

- `feat: 승인 Facade 흐름과 로컬 반영 실패 기록 구현`

## SUB-TASK-010. Presentation 계층: 승인 요청·응답 모델

### 참고 문서

D1, A6, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/presentation/request/ApprovePaymentReq.java`
- `src/main/java/com/ecommerce/project/payment/internal/presentation/response/ApprovePaymentRes.java`
- `src/test/java/com/ecommerce/project/payment/internal/presentation/ApprovePaymentModelTest.java`

### 자세한 설명

HTTP에서 받을 승인 입력과 사용자에게 돌려줄 응답을 정의한다. 
요청 본문에는 buyerId와 pgPaymentKey를 받고, paymentId는 경로에서 받는다. 
이 입력을 내부 ApprovePaymentCommand로 변환한다.

예를 들어 `POST /payments/500/approve` 요청은 결제 500을 대상으로 한다. 
요청자가 금액이나 PG 주문번호, 승인 멱등키를 변경하는 필드는 추가하지 않는다.

응답은 내부 ApprovePaymentResult에서 필요한 결제 정보와 현재 상태만 변환한다. Entity·PG 원본 응답·비밀키·내부 승인 멱등키는 담지 않는다. 필수값·ID·결제 키 검증과 요청/결과 변환을 테스트한다. HTTP 상태 선택은 다음 Controller SubTask가 담당한다.

### Commit

- `feat: 결제 승인 HTTP 입력과 응답 모델 정의`

## SUB-TASK-011. Presentation 계층: 승인 Controller와 HTTP 응답

### 참고 문서

D1, A6, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/presentation/controller/ApprovePaymentController.java`
- `src/test/java/com/ecommerce/project/payment/internal/presentation/controller/ApprovePaymentControllerTest.java`

### 자세한 설명

Controller가 POST /payments/{paymentId}/approve를 받아 입력을 검사하고 승인 UseCase를 호출한다. 내부 결과를 사용자 응답으로 바꾼다.

| 처리 결과 | HTTP 응답 |
|---|---|
| 최종 결과 확인 | 200 |
| 승인 진행 중 또는 UNKNOWN | 202 |
| 잘못된 입력 | 400 |
| 권한 없음 또는 다른 사람의 결제 | 403 |
| 결제 없음 | 404 |
| 다른 키로 재요청하거나 승인 시작 조건 충돌 | 409 |

예를 들어 이미 성공한 결제에 같은 키로 다시 요청하면 기존 결과를 반환하고, 다른 키로 교체하려는 요청은 거부한다. 기존 오류 응답 형식을 사용하며 PG 원본 오류나 비밀키를 반환하지 않는다. MVC 테스트로 입력 검증·UseCase 전달 값·상태 코드·응답 변환을 검증한다.

### Commit

- `feat: 결제 승인 HTTP Controller 구현`

## SUB-TASK-012. Application·Persist 통합: 트랜잭션 경계와 동시 승인 검증

### 참고 문서

D1, D3, D6, A3, A4, A5, T1

### 변경 대상

- `src/test/java/com/ecommerce/project/payment/ApprovePaymentIntegrationTest.java`
- `src/test/java/com/ecommerce/project/payment/ApprovePaymentConcurrencyIntegrationTest.java`

### 자세한 설명

앞선 단계들을 실제 MySQL과 PgClient 테스트 대역에 연결해, 단위 테스트만으로 확인할 수 없는 저장 시점과 동시 실행을 검증한다. 각 SubTask에서 작성한 검증을 재사용하고 같은 시나리오를 불필요하게 복제하지 않는다.

테스트 대역의 승인 메서드 호출 시점에 별도 DB 연결에서 IN_PROGRESS와 pgPaymentKey가 조회되는지 확인한다. 대역 실행 시점에 활성 DB 트랜잭션이 없고 다른 연결이 주문·결제 잠금을 획득할 수 있는지도 검증한다. 실제 HTTP 주소·인증 헤더·직렬화·네트워크 제한 시간은 검증하지 않는다.

같은 결제에 동시에 승인 요청이 들어오는 경우, 같은 주문의 다른 결제가 승인 시작을 시도하는 경우, 로컬 결과가 중복 전달되는 경우를 검증한다. 최초 승인 호출과 주문·재고 후속 변경이 중복되지 않아야 한다.

정상 성공·최종 실패와 후속 처리 롤백, 테스트 대역의 결과 불명확 응답 후 UNKNOWN 보존, 금액 불일치, 로컬 실패 로그도 전체 흐름으로 연결해 확인한다. 만료 Scheduler와 승인 간 전체 동시성 테스트는 만료 구현이 있는 TASK-008에서 연결하되, 여기서 만든 잠금 규칙을 그대로 사용한다. 이후 기능을 이 Task에서 앞당겨 구현하지 않는다.

테스트 전용 PgClient 설정은 테스트 소스에서만 제공한다.

### Commit

- `test: 결제 승인 트랜잭션 경계와 동시 처리 검증`

## 주문 상태와 예약 보장

D6의 ORD-UC-028, 029를 승인 결과 반영에도 적용한다.
성공 시 주문 `PAID`와 예약 `CONFIRMED`, 최종 실패 시 주문 `CANCELLED`와 모든 예약 `RELEASED`를 같은 트랜잭션으로 반영한다.
승인 시작 단계에서는 잠근 주문의 `READY` 상태로 예약 유지 여부를 확인하며 별도 예약 조회 API는 사용하지 않는다.

예를 들어 주문 취소 반영 후 두 번째 재고의 해제가 실패하면 결제·주문·첫 번째 재고 변경까지 모두 취소한다.
커밋 후에는 주문 `READY`와 모든 예약 `RESERVED`가 함께 복원되어야 한다.
테스트에서는 중간 API 호출만 확인하지 말고 실제 저장된 전체 상태를 확인한다.

## 최종 검증 조건

- PgClient 테스트 대역 호출 시 별도 DB 연결에서 IN_PROGRESS와 결제 키가 조회되며, 대역 실행 중 DB 트랜잭션과 주문·결제 잠금을 유지하지 않는다.
- 재고 확정·해제 도중 하나가 실패하면 결제·주문·재고 변경이 모두 취소된다.
- 동시·중복 승인에서도 최초 PG 승인과 재고 후속 처리가 중복 실행되지 않는다.
- 금액·식별자 불일치, 통신 시간 초과, 로컬 저장 실패를 최종 결제 실패로 잘못 처리하지 않는다.
- 최종 실패 결과 반영의 중간 오류 후 Order READY와 해당 주문의 모든 RESERVED 예약이 함께 복원된다(ORD-UC-028, 029).
- Infra 변경은 PgClient 인터페이스와 입력·결과 모델에 한정하며, 실제 Toss HTTP 구현·연결 설정·네트워크 검증은 포함하지 않는다.
- PG 결과는 테스트 대역으로 검증하고 운영 코드에 가짜 PG 성공 구현을 추가하지 않는다.
