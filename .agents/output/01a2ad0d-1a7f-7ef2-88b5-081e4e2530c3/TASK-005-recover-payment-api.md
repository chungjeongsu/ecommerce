# 결제 복구 유스케이스 및 Scheduler 구현 계획

## 작업 정보

- task_id: TASK-005
- depends_on: [TASK-004]
- branch_name: v1/feat/payment-api-task-005
- worktree: .worktree/01a2ad0d-1a7f-7ef2-88b5-081e4e2530c3/task-005

## 목적

결제 결과를 아직 모르거나 Toss 결과를 우리 DB에 반영하지 못한 결제를 찾아, Toss에 다시 확인하고 필요한 처리를 마무리한다.

## 작업 범위

서버가 주기적으로 복구할 결제를 찾아 `RecoverPaymentUseCase`를 실행한다. 
이처럼 일정 주기로 기능을 실행하는 진입점을 Scheduler라고 한다.

예를 들어 Toss에서는 결제 `500`이 성공했는데 우리 서버가 재고를 반영하다 실패했다면, 
다시 승인받는 대신 이미 성공한 결과를 DB에 반영한다. 
결과 자체를 모를 때는 원래의 요청 값과 멱등키로 복구한다.

복구는 내부 Scheduler에서 실행하며 사용자가 직접 호출하는 수동 복구 HTTP API는 만들지 않는다. 
Webhook 수신은 이번 구현에서 제외하고 후속 요구사항으로 보류한다. 
근거 규칙은 PAY-UC-025, 033~041, 062다.

## 참고 문서

- D6: `.agents/infos/domain/order/usecase.md` — ORD-UC-028, ORD-UC-029
- D1: `.agents/infos/domain/payment/usecase.md`
- A5: `.agents/infos/architecture/convention/persist/Repository.md`
- T1: `.agents/infos/testing/test.md`
- A3: `.agents/infos/architecture/convention/application/application.md`
- A4: `.agents/infos/architecture/convention/application/UseCaseFacade.md`
- A7: `.agents/infos/architecture/convention/presentation/EntryPoint.md`
- A9: `.agents/infos/architecture/convention/config/Properties.md`

## 핵심 구현 및 검증 규칙

각 SubTask는 하나의 커밋으로 묶는다. 먼저 기대하는 동작을 테스트로 작성하고, 그 테스트를 통과하는 코드를 만든 뒤 읽기 쉽게 정리한다. 이를 테스트 주도 개발(TDD)이라고 한다. 이미 구현되어 수정할 필요가 없는 계층은 새로 만들지 않는다.

데이터를 주고받는 경계마다 필요한 값만 담은 전달용 객체(DTO)를 사용한다. 예를 들어 사용자에게 받은 HTTP 요청, 내부 기능에 전달할 Command, Toss에 보낼 요청은 서로 다른 타입으로 만든다. 사용자 객체 전체나 데이터베이스 조회 기능을 다른 모듈에 넘기는 대신, 필요한 값과 결과를 공개 API로 전달한다.

기존 JPA 도메인 모델은 재사용한다. 이번 작업 때문에 프로젝트 전체의 저장 구조를 다시 나누지는 않는다. 업무상 거부 사유는 기존 `BusinessException`과 모듈별 오류 코드로 표현한다. 예를 들어 없는 결제를 조회하면 결제 모듈의 오류 코드로 응답한다.

실행기가 부모 브랜치 `v1/feat/payment-api`에서 작업 브랜치를 준비한다. 먼저 끝나야 하는 Task는 `depends_on`에 적혀 있으며, 그 결과가 부모 브랜치에 반영된 다음 후속 Task를 시작한다.

각 Task는 관련 테스트와 `./gradlew build`를 통과해야 한다. 실제 저장·잠금·전체 취소 동작은 MySQL을 띄우는 Testcontainers로 확인한다. PG 연동은 실제 결제 대신 테스트용 HTTP 서버로 확인한다. 실행하지 못한 검증은 성공으로 기록하지 않는다. 저장 구조를 바꿔야 하면 기존 SQL 파일을 고치지 않고, 다음 미사용 버전의 Flyway 파일을 추가한다.

## SUB-TASK-001. Persist 계층: 복구 후보 배치 조회

### 참고 문서

D1, A5, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/persist/PaymentRepository.java`
- `src/test/java/com/ecommerce/project/payment/internal/persist/PaymentRepositoryTest.java`

### 자세한 설명

서버가 복구할 결제를 한 번에 제한된 수만큼 DB에서 읽는다. 
결과 미확정(`UNKNOWN`) 결제와 일정 시간 이상 진행 상태(`IN_PROGRESS`)에 머문 결제가 대상이다.

예를 들어 Toss에서 성공했지만 로컬 저장이 취소되어 여전히 `IN_PROGRESS`인 결제도 후보에 포함한다. 
한꺼번에 모든 결제를 읽지 않고 마지막으로 읽은 ID 다음부터 이어 읽는 ID 커서 방식으로 배치를 나눈다.

얼마나 오래 머무르면 복구할지와 실행 주기는 설정값으로 받는다. 
임의의 고정 시간을 업무 규칙으로 추가하지 않는다. 
후보 조회 이후 다른 요청이 이미 처리했을 수 있으므로, 실제 변경 직전에 잠근 상태로 다시 확인한다.

### Commit

- `feat: 미확정 결제 복구 후보 조회 구현`

## SUB-TASK-002. Application 계층: PG 조회와 동일 요청 복구

### 참고 문서

D1, A3, A4, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/usecase/RecoverPaymentUseCase.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/command/RecoverPaymentCommand.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/result/RecoverPaymentResult.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/RecoverPaymentUseCaseFacade.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/RecoverPaymentUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/RecoverPaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/RecoverPaymentIntegrationTest.java`

### 자세한 설명

복구 기능은 먼저 Toss에 현재 결제 상태를 물어본 뒤 다음 행동을 선택한다.

| Toss 조회 결과 | 다음 행동 |
|---|---|
| 이미 성공·최종 실패·만료 | 승인을 다시 요청하지 않고 해당 결과를 로컬 DB에 반영 |
| 로컬 결제가 UNKNOWN이고 최종 결과가 아직 확인되지 않음 | 원래 값과 멱등키로 승인 재요청 |
| 재요청 후에도 처리 중 또는 불명확 | 결제·주문·예약을 임의로 종료하지 않고 유지 |

승인을 다시 보낼 때는 저장된 `paymentKey`, `pgOrderId`, `amount`, `pgApprovalIdempotencyKey` 네 값을 그대로 쓴다. 
새 결제 번호나 새 멱등키를 만들지 않는다.

예를 들어 Toss가 이미 `DONE`이라고 답하면 승인 API를 또 호출하지 않고 `ApprovePaymentUseCaseImpl.applyResult()`로 결과만 반영한다. 
`IN_PROGRESS`를 결과 미확정으로 분류할 때도 최종 실패라고 추측하지 않는다. 
Toss와 통신하는 동안 DB 잠금을 잡지 않는다.

여러 복구 작업이 겹쳐도 PG 요청은 같은 멱등키를 사용하고, 
로컬 변경은 잠금으로 한 번만 반영되는지 테스트한다.

### Commit

- `feat: 동일 멱등키 기반 미확정 결제 복구 구현`

## SUB-TASK-003. Presentation·Config 계층: 복구 Scheduler

### 참고 문서

D1, A7, A9, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/presentation/scheduler/RecoverPaymentScheduler.java`
- `src/main/java/com/ecommerce/project/payment/internal/config/PaymentSchedulingConfig.java`
- `src/main/java/com/ecommerce/project/payment/internal/config/PaymentProperties.java`
- `src/test/java/com/ecommerce/project/payment/internal/presentation/scheduler/RecoverPaymentSchedulerTest.java`

### 자세한 설명

복구 Scheduler가 설정된 주기마다 후보를 읽어 각 결제 ID를 복구 기능에 전달한다. 
업무 판단은 복구 UseCase가 담당하고 Scheduler는 실행과 개별 실패 기록을 담당한다.

예를 들어 후보가 `500`, `501`, `502`일 때 `500`이 실패해도 `501`과 `502`의 복구는 계속 진행한다. 
실행 주기, 한 번에 읽을 수, 진행 정체 기준, 기능 활성화 여부는 설정으로 바꿀 수 있게 한다.

스케줄이 겹치거나 서버가 여러 대여도 같은 결제의 결과가 두 번 반영되지 않는지 실제 구성 요소를 연결한 통합 테스트로 확인한다.

### Commit

- `feat: 결제 복구 스케줄 진입점 구현`

## 주문 상태와 예약 보장

D6의 ORD-UC-028, 029와 PAY-UC-037~039에 따라 결과가 불명확한 동안 주문은 `READY`, 모든 예약은 `RESERVED`로 유지한다. 
복구 후보를 처리할 때 예약 조회 API를 새로 호출하지 않는다.

PG 결과가 최종 실패로 확인되면 ApprovePaymentUseCaseImpl의 결과 반영 메서드가 주문 취소와 모든 예약 해제를 함께 저장한다. 
실패 시에는 전체가 이전 상태로 복원되는지 확인한다. 
성공·실패·만료 결과를 반영할 때는 ApprovePaymentUseCaseImpl의 결과 반영 메서드를 재사용한다.

## 최종 검증 조건

- UNKNOWN 결제 재호출은 원래의 결제 키·PG 주문번호·금액·멱등키를 그대로 사용한다.
- PG에서 이미 성공했다면 승인 재요청 없이 로컬 결과만 다시 반영한다.
- 결과가 불명확한 동안 주문 READY와 재고 예약 RESERVED가 유지된다.
- 복구와 일반 승인이 동시에 실행되어도 주문·재고 후속 처리가 한 번만 반영된다.
