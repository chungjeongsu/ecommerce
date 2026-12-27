# 결제 만료 유스케이스 및 Scheduler 구현 계획

## 작업 정보

- task_id: TASK-008
- depends_on: [TASK-007]
- branch_name: v1/feat/payment-api-task-008
- worktree: .worktree/01a2ad0d-1a7f-7ef2-88b5-081e4e2530c3/task-008

## 목적

결제 기한이 지난 항목을 서버가 찾아, 실제 결제 결과를 확인하고 주문과 재고 예약을 함께 마무리한다.

## 작업 범위

서버가 일정 주기로 `ExpirePaymentScheduler`를 실행해 기한이 지난 결제를 찾고 `ExpirePaymentUseCase`에 처리를 요청한다.

예를 들어 아직 승인을 시작하지 않은 결제가 기한을 넘겼다면 만료할 수 있다. 이미 승인 요청을 보낸 결제는 Toss에 성공 여부를 먼저 물어봐야 한다. 시간이 지났다는 이유만으로 성공했을지도 모르는 결제를 종료하지 않는다.

이 Task는 내부 자동 실행 기능이다. 외부에서 강제로 만료하는 HTTP API는 만들지 않는다. 근거 규칙은 PAY-UC-052~064다.

## 참고 문서

- D1: `.agents/infos/domain/payment/usecase.md`
- A5: `.agents/infos/architecture/convention/persist/Repository.md`
- A11: `.agents/infos/architecture/tool/flyway.md`
- T1: `.agents/infos/testing/test.md`
- D3: `.agents/infos/domain/payment/internal-object.md`
- D4: `.agents/infos/domain/order/aggregate-root.md`
- D6: `.agents/infos/domain/order/usecase.md`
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

## SUB-TASK-001. Persist 계층: 기한 경과 후보 배치 조회

### 참고 문서

D1, A5, A11, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/persist/PaymentRepository.java`
- `src/test/java/com/ecommerce/project/payment/internal/persist/PaymentRepositoryTest.java`

### 자세한 설명

서버가 `expiresAt`이 지났고 아직 최종 상태가 아닌 결제를 DB에서 제한된 수만큼 읽는다. 마지막으로 읽은 ID 다음부터 이어 읽어 대량의 결제를 나누어 처리한다.

주문 정보가 필요하면 Order 공개 API에 요청한다. Payment 조회에서 Order 테이블까지 직접 조인해 읽지는 않는다. 실제 결과를 반영하기 전에는 같은 주문의 다른 미종료 결제와 성공 결제도 잠근 상태로 확인한다.

예를 들어 처리 실패가 계속되는 결제 `500`이 있어도 뒤의 후보 `501`을 계속 처리할 수 있어야 한다. 실제 조회 성능을 보고 필요한 경우에만 만료 시각·상태·ID 인덱스를 다음 Flyway 버전으로 추가한다.

### Commit

- `feat: 결제 만료 대상 배치 조회 구현`

## SUB-TASK-002. Application 계층: PG 확인 기반 만료와 복구

### 참고 문서

D1, D3, D4, D6, A3, A4, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/usecase/ExpirePaymentUseCase.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/command/ExpirePaymentCommand.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/result/ExpirePaymentResult.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/ExpirePaymentUseCaseFacade.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/ExpirePaymentUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/ExpirePaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/ExpirePaymentIntegrationTest.java`

### 자세한 설명

만료 기능이 Clock에서 현재 시각을 받아 결제 상태에 따라 처리한다. 
Domain 객체에도 시각을 직접 읽게 하지 않고 현재 시각을 전달한다.

| 결제 또는 PG 상태 | 처리 |
|---|---|
| 준비 상태 READY이고 기한 도달 | `expire(now)`로 만료 |
| 승인 진행 중 IN_PROGRESS 또는 미확정 UNKNOWN | DB 트랜잭션 밖에서 PG 조회 |
| PG가 성공 DONE 확인 | 일반 승인 성공과 같은 결과 반영 |
| PG가 최종 실패 ABORTED 확인 | 일반 승인 실패와 같은 결과 반영 |
| PG가 만료 EXPIRED 확인 | `expireByPgConfirmation()`으로 만료 |
| PG 결과 불명확 | 상태 유지 |

같은 주문의 다른 결제도 함께 확인한다. 예를 들어 결제 `500`의 기한이 지났어도 결제 `501`이 `UNKNOWN`이면 주문과 재고 예약을 종료하지 않는다. 아직 반영하지 못한 성공 결과가 있을 가능성도 확인한다.

PG 조회 후에는 Order → Payment 순으로 잠그고 상태를 다시 확인한다. 다른 READY 결제의 신규 승인도 같은 주문 잠금 아래 기한을 검사한다. 종료해도 되는 주문에서만 결제 EXPIRED, 주문 EXPIRED, 예약 RELEASED를 한 트랜잭션으로 반영한다.

Toss에서 이미 성공한 결제를 로컬에 저장하지 못한 경우에는 승인을 다시 요청하지 않고 ApprovePaymentUseCaseImpl의 결과 반영 메서드만 재시도한다.

### Commit

- `feat: 결제 주문 재고의 원자적 만료 구현`

## SUB-TASK-003. Presentation·Config 계층: 만료 Scheduler와 회귀 검증

### 참고 문서

D1, A7, A9, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/presentation/scheduler/ExpirePaymentScheduler.java`
- `src/main/java/com/ecommerce/project/payment/internal/config/PaymentProperties.java`
- `src/main/java/com/ecommerce/project/payment/internal/config/PaymentSchedulingConfig.java`
- `src/test/java/com/ecommerce/project/payment/internal/presentation/scheduler/ExpirePaymentSchedulerTest.java`
- `src/test/java/com/ecommerce/project/payment/PaymentLifecycleConcurrencyIntegrationTest.java`

### 자세한 설명

만료 Scheduler는 설정된 주기와 배치 크기로 후보를 읽어 만료 기능에 전달한다. 개별 실패는 다른 후보와 분리해 처리하고, 활성화 여부도 설정으로 받는다. 만료 여부와 PG 결과 판단은 Scheduler가 아니라 UseCase가 담당한다.

예를 들어 복구 Scheduler와 만료 Scheduler가 결제 `500`을 동시에 처리해도 주문을 두 번 바꾸거나 재고를 두 번 해제하지 않아야 한다. 승인·복구·재시도·만료가 연결되는 전체 흐름도 테스트한다.

기존 모듈의 테스트와 모듈 경계 검증을 실행하고, 각 모듈이 다른 모듈 내부 구현 대신 공개 API를 사용하는지 확인한다.

### Commit

- `feat: 결제 만료 스케줄 및 전체 생명주기 검증`

## 주문 상태와 예약 보장

D6의 ORD-UC-028, 029를 만료 처리에 적용한다. Order가 `READY`인 동안 모든 예약은 유지하고, 만료를 확정할 때 주문 `EXPIRED`와 해당 주문의 전체 예약 `RELEASED`를 하나의 트랜잭션으로 저장한다.

예를 들어 두 항목 중 첫 예약을 해제한 뒤 두 번째 해제가 실패하면, 첫 예약까지 `RESERVED`로 돌아오고 주문도 `READY`로 복원되어야 한다. 주문 상태와 전체 예약이 함께 복원되는 것을 실제 MySQL로 테스트한다. 별도 예약 조회 API를 추가해 이 보장을 대신하지 않는다.

## 최종 검증 조건

- 기한 직전·동일·직후 및 PG의 성공·최종 실패·만료·처리 중·불명확 결과를 각각 검증한다.
- 같은 주문에 미확정 결제가 남아 있으면 주문과 재고 예약을 유지한다.
- 만료 처리 중 하나라도 실패하면 결제·주문·재고 변경이 모두 취소된다.
- 승인·복구·만료와 복수 Scheduler가 동시에 실행되어도 결과를 중복 반영하지 않는다.
- 결제 API와 기존 관련 모듈 테스트, build가 통과하며 실행하지 못한 검증을 남기지 않는다.
- 만료와 전체 예약 해제가 함께 저장되거나 함께 롤백되어 READY 주문에 해제된 예약이 남지 않는다(ORD-UC-028, 029).
