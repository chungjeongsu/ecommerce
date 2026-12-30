# 주문과 승인 전 결제의 독립적인 만료 처리 구현 계획

## 작업 정보

- task_id: TASK-009
- depends_on: [TASK-008]
- branch_name: v1/feat/refactor-new-domain-rule-task-009
- worktree: .worktree/01a2c209-6244-74b0-bef6-86003a938575/task-009

## 목적

주문 기한이 되면 Order가 결제 이력을 확인해 진행 중·결과 불명·성공이 없을 때 주문을 만료하고 예약을 해제한다. 승인 전 Payment는 자신의 기한까지 READY를 유지하고 Payment가 별도로 만료한다.

## 작업 범위

Order 만료 처리에서 Payment 변경을 제거하고 READY Payment의 만료를 주문 상태·기한에서 분리한다. 진행 중 결제의 PG 조회와 원자적인 최종 결과 반영은 유지한다.

## 참고 문서

- 문서 Key의 경로: [참고 문서](notes/references.md)
- 선행 필독: [변경 분석과 공통 구현 규칙](notes/change-analysis.md)
- 이 Task의 근거: O3, Y2, Y3, I3, A4, A8, T1

Sub-Task는 아래 순서로 진행한다. 각 구현 커밋에는 해당 행위의 테스트를 포함한다. 타입·공개 계약 변경으로 컴파일이 깨지는 직접 소비자 수정은 같은 커밋에 포함하고, 롤백·동시성 검증은 해당 협력이 연결된 뒤 수행한다.

## SUB-TASK-001. 주문 종료용 결제 이력 API를 조회 전용 행위로 변경

### 참고 문서

O3, Y3, A6, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/api/PrepareOrderTerminationApi.java`
- `src/main/java/com/ecommerce/project/payment/api/request/PrepareOrderTerminationReq.java`
- `src/main/java/com/ecommerce/project/payment/api/response/PrepareOrderTerminationRes.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/PrepareOrderTerminationApiImpl.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/PrepareOrderTerminationApiImplTest.java`
- `src/test/java/com/ecommerce/project/payment/PrepareOrderTerminationApiIntegrationTest.java`

### 자세한 설명

PrepareOrderTerminationApi는 전체 결제 이력에서 종료 가능 여부·이유만 반환하고 READY Payment 상태를 변경하지 않는다. IN_PROGRESS·UNKNOWN·DONE은 차단하고 READY·ABORTED·EXPIRED는 주문 기한 이후 만료를 막지 않는다. DONE의 이유 이름도 ‘주문에 성공 반영 필요’ 대신 ‘결제 완료’ 의미로 정리하고 직접 소비자를 함께 수정한다.

승인 시작과 경쟁하므로 필요한 Payment 잠금은 유지한다. 조회 전용 행위라는 뜻을 readOnly 트랜잭션이나 무잠금으로 해석하지 않는다. 이력 조합별 반환값과 모든 Payment 상태의 불변을 단위·통합 테스트한다.

### Commit

- `refactor: 주문 종료용 결제 API에서 상태 변경 제거`

## SUB-TASK-002. Order 취소·만료와 전체 예약 해제 연결 정비

### 참고 문서

O3, Y3, I3, A4, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/application/ExpireOrderUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/order/internal/application/CancelOrderUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/domain/Payment.java`
- `src/test/java/com/ecommerce/project/order/internal/application/ExpireOrderUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/order/internal/application/CancelOrderUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/order/ExpireOrderIntegrationTest.java`
- `src/test/java/com/ecommerce/project/payment/internal/domain/PaymentTest.java`

### 자세한 설명

Order 루트를 먼저 잠그고 다음 세 조건을 모두 만족하는지 확인한다.

1. 주문 상태가 ACCEPTED다. CANCELLED·EXPIRED는 다시 만료하지 않는다.
2. 현재 시각이 Order.expiresAt 이상이다.
3. 해당 주문의 전체 Payment 이력에 IN_PROGRESS·UNKNOWN·DONE이 하나도 없다.

이력 없음 또는 READY·ABORTED·EXPIRED만 있으면 3번을 만족한다. DONE이 있으면 결제 완료 주문이므로 기한이 지나도 만료하지 않는다. IN_PROGRESS·UNKNOWN이 있으면 PG 결과 확인 전까지 주문과 예약을 유지한다.

조건 검증 후 Order.EXPIRED와 모든 RESERVED 예약의 RELEASED 전환을 한 트랜잭션으로 처리한다. 실패하면 전체를 롤백하며 Payment 상태는 변경하지 않는다. 취소 역시 진행 중·UNKNOWN·DONE을 차단한다.

Payment.expireByOrderExpiration은 전체 참조 확인 후 제거하고 직접 소비자·단위 테스트를 함께 정리한다. 주문 종료가 승인 전 Payment 상태를 바꾸지 않는지, 예약 해제 실패 시 주문 상태까지 롤백되는지 검증한다.

### Commit

- `refactor: 주문 종료와 예약 해제를 결제 상태 변경에서 분리`

## SUB-TASK-003. READY Payment를 자체 기한으로 만료

### 참고 문서

Y2, Y3, A4, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/ExpirePaymentUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/ExpirePaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/internal/domain/PaymentTest.java`
- `src/test/java/com/ecommerce/project/payment/ExpirePaymentIntegrationTest.java`

### 자세한 설명

READY Payment는 currentTime >= Payment.expiresAt이면 EXPIRED로 전환한다. Order 상태·주문 기한 도달·다른 결제의 최종 상태를 조건으로 요구하지 않는다. 이 전환만으로 Order를 자동 만료하거나 예약을 해제하지 않는다.

승인 시작의 주문 상태·기한 재검증을 유지해 주문 만료 뒤 남은 READY 결제를 승인할 수 없게 한다. 경계 시각, 기한 전 거절, 주문 상태 차이, 다른 결제 이력과 무관한 READY 자체 만료를 테스트한다.

### Commit

- `feat: READY 결제를 자체 기한으로 독립 만료`

## SUB-TASK-004. 진행 중·UNKNOWN의 PG 확인과 결과 반영

### 참고 문서

Y2, Y3, O3, A4, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/ExpirePaymentUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/ExpirePaymentUseCaseFacade.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/ExpirePaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/ExpirePaymentIntegrationTest.java`

### 자세한 설명

IN_PROGRESS·UNKNOWN은 로컬 시각만으로 만료하지 않고 트랜잭션 밖에서 PG를 조회한다. 확인된 성공·최종 실패·만료는 기존 공통 결과 반영 경로로 전달하고 불명확한 결과는 상태·예약을 유지한다.

PG 만료와 주문 기한이 다르면 Payment의 확정 결과와 Order의 기한 조건을 분리한다. 주문 기한 전에는 Order를 강제로 만료하지 않고 예약을 유지하며, 주문 기한 도달 후 전체 결제 이력으로 종료 여부를 결정한다. 성공·최종 실패의 원자성·실패 로그·재시도는 유지한다.

PG 호출 중 DB 트랜잭션이 없는지, 불명확 결과 보존과 확인된 결과별 후속 처리·실패 롤백을 검증한다.

### Commit

- `refactor: 진행 중 결제 만료의 PG 확인과 결과 반영 경계 정비`

## SUB-TASK-005. 주문·결제 만료 후보 조회와 스케줄러 연결

### 참고 문서

O3, Y3, A4, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/FindExpirationCandidatesUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/persist/PaymentRepository.java`
- `src/main/java/com/ecommerce/project/payment/internal/presentation/scheduler/ExpirePaymentScheduler.java`
- `src/main/java/com/ecommerce/project/order/internal/presentation/scheduler/OrderExpirationScheduler.java`
- `src/main/java/com/ecommerce/project/order/internal/persist/OrderRepository.java`
- `src/test/java/com/ecommerce/project/payment/internal/presentation/scheduler/ExpirePaymentSchedulerTest.java`
- `src/test/java/com/ecommerce/project/order/OrderExpirationSchedulerIntegrationTest.java`

### 자세한 설명

Payment 후보는 Payment 자체 기한으로 조회한다. Order 후보는 status=ACCEPTED AND expiresAt<=현재 시각으로 조회하되, 조회 결과만으로 종료하지 않고 실행 트랜잭션에서 주문 상태·기한·전체 결제 이력을 다시 검증한다. 각 스케줄러를 새 만료 흐름에 연결하고 기존 실행 주기·재시도 정책은 유지한다.

Clock을 사용해 기한 전후 후보를 검증하고 종료된 Payment가 다시 처리되지 않는지 확인한다. Order 후보에 DONE+ACCEPTED가 포함되어도 종료 유스케이스가 안전하게 건너뛰는지 검증한다. 단순 위임을 중복 테스트하기보다 후보 조건과 실제 스케줄러 연결을 확인한다.

### Commit

- `refactor: 주문과 결제의 독립 만료 후보 및 스케줄러 연결`

## SUB-TASK-006. 서로 다른 기한과 승인 시작 경쟁 검증

### 참고 문서

O3, Y2, Y3, A8, T1

### 변경 대상

- `src/test/java/com/ecommerce/project/payment/ExpirePaymentIntegrationTest.java`
- `src/test/java/com/ecommerce/project/order/ExpireOrderIntegrationTest.java`
- `src/test/java/com/ecommerce/project/payment/PaymentOrderExpirationConcurrencyIntegrationTest.java`

### 자세한 설명

다음 기한 조합을 실제 트랜잭션으로 검증한다.

| 조건 | 먼저 처리한 뒤의 상태 |
|---|---|
| Order 기한 < Payment 기한 | Order 만료·예약 해제, Payment READY 유지 후 자체 기한에 EXPIRED |
| Payment 기한 < Order 기한 | Payment만 EXPIRED, Order·예약 유지 후 주문 기한에 종료 |
| 같은 기한 | 스케줄러 실행 순서가 달라도 같은 최종 상태 |

이력 없음·여러 READY·IN_PROGRESS·UNKNOWN·DONE 각각과 예약 해제 중 예외를 검증한다. MySQL에서 승인 시작↔주문 만료의 실행 순서를 제어하고 Order → Payment → Inventory 잠금 순서와 한쪽만 성공하는 결과를 확인한다.

### Commit

- `test: 독립 만료 기한 조합과 승인 시작 경쟁 검증`

## SUB-TASK-007. 전체 변경 흐름과 마이그레이션 최종 회귀 검증

### 참고 문서

P3, I3, O3, Y3, A2, A9, T1

### 변경 대상

- `src/test/java/com/ecommerce/project/product/ProductDeletionHistoryIntegrationTest.java`
- `src/test/java/com/ecommerce/project/product/RestoreProductApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/product/RestoreVariantApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/order/OrderModuleBoundaryTest.java`
- `src/test/java/com/ecommerce/project/order/OrderPaidMigrationIntegrationTest.java`
- `src/test/java/com/ecommerce/project/product/ProductDeletionModelMigrationIntegrationTest.java`

### 자세한 설명

앞선 기능 테스트를 연결해 상품 삭제 → 기존 결제 완료 → 재고 마감, 상품 복구 → 별도 판매 재개 → 재주문 흐름을 검증한다. 새로 검증할 전체 흐름만 보강하고 같은 규칙의 중복 테스트는 만들지 않는다.

신규 DB·V8 업그레이드와 모듈 경계를 확인한다. JDK21·Docker/MySQL 환경을 확인한 뒤 ./gradlew test bootJar로 전체 검증한다. 미실행·실패 항목은 통과로 표시하지 않는다. 필요한 통합 테스트 보강을 커밋하고 전체 명령 결과는 검증 보고에 기록한다.

### Commit

- `test: 도메인 변경 전체 흐름과 마이그레이션 회귀 검증`

## 최종 검증 조건

- [ ] ACCEPTED 주문만 기한 도달 후 만료 후보가 되며 실행 시 전체 이력에 IN_PROGRESS/UNKNOWN/DONE이 없을 때만 종료·예약 해제한다. Payment 상태는 변경하지 않는다.
- [ ] READY Payment는 자체 기한만으로 만료하고 주문 상태에 좌우되지 않는다. 주문 만료 후 승인 시작을 거절한다.
- [ ] 진행 중·UNKNOWN은 PG 확인 없이 만료하지 않고 확인 후 필요한 후속 변경을 원자적으로 반영한다.
- [ ] 기한 전후·동시각·스케줄러 순서 차이·MySQL 승인 경쟁의 결과가 규칙과 일치한다.
- [ ] 전체 ./gradlew test bootJar, 모듈 경계, 빈 DB 및 기존 데이터 전환 검증이 통과하고 미실행 항목을 명시한다.

