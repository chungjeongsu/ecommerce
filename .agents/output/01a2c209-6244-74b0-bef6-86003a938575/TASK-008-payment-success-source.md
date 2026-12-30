# 결제 완료 기준 일원화와 실제 예약 검증 구현 계획

## 작업 정보

- task_id: TASK-008
- depends_on: [TASK-007]
- branch_name: v1/feat/refactor-new-domain-rule-task-008
- worktree: .worktree/01a2c209-6244-74b0-bef6-86003a938575/task-008

## 목적

결제 성공은 Payment.DONE에 저장하고 주문은 ACCEPTED를 유지한다. 이후 결제·재시도·취소·만료 여부는 결제 이력과 실제 예약을 확인한다. ACCEPTED만 보고 결제 완료나 RESERVED를 추정하지 않는다.

## 작업 범위

Order.READY를 ACCEPTED로 변경하고 Order.PAID 제거, 결제 성공·복구의 원자적 반영, 예약 확인 공개 API, 결제 생성·시작·재시도 및 기존 협력 API 정비, V11 전환을 하나의 호환성 변경으로 처리한다.

## 참고 문서

- 문서 Key의 경로: [참고 문서](notes/references.md)
- 선행 필독: [변경 분석과 공통 구현 규칙](notes/change-analysis.md)
- 이 Task의 근거: O2, O3, Y2, Y3, I3, A2, A6, A8, A9, T1

Sub-Task는 아래 순서로 진행한다. 각 구현 커밋에는 해당 행위의 테스트를 포함한다. 타입·공개 계약 변경으로 컴파일이 깨지는 직접 소비자 수정은 같은 커밋에 포함하고, 롤백·동시성 검증은 해당 협력이 연결된 뒤 수행한다.
설명에 사용한 ACCEPTED는 최종 주문 접수 상태 이름이다. SUB-TASK-001~006의 구현은 기존 Order.READY 타입을 사용하고, SUB-TASK-007에서 생성·조회·검증 경로를 함께 ACCEPTED로 전환한다.

## SUB-TASK-001. 실제 주문 예약 상태 확인 공개 API

### 참고 문서

O3, Y3, I3, A6, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/api/GetOrderReservationStatusApi.java`
- `src/main/java/com/ecommerce/project/inventory/api/request/GetOrderReservationStatusReq.java`
- `src/main/java/com/ecommerce/project/inventory/api/response/GetOrderReservationStatusRes.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/GetOrderReservationStatusApiImpl.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/GetOrderReservationStatusApiImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/GetOrderReservationStatusApiIntegrationTest.java`

### 자세한 설명

결제 흐름이 주문 ID와 기대 OrderItem ID·Variant ID·수량 목록을 전달하면 실제 예약이 빠짐없이 정확히 대응하고 모두 RESERVED인지 반환한다. 예약 없음·일부 누락·수량 불일치·CONFIRMED·RELEASED는 false다. Entity·내부 상태 객체를 반환하지 않는다.

호출자 트랜잭션에 참여하고 필요한 Inventory 잠금은 기존 공통 ID 순서로 확보한다. 상품 미삭제 여부를 재확인하지 않아 삭제 후 기존 주문의 결제 처리를 차단하지 않는다. 정상·누락·최종 상태·수량 오류와 실제 저장소 조회를 단위·MySQL 테스트한다.

### Commit

- `feat: 주문의 실제 예약 상태 확인 API 추가`

## SUB-TASK-002. Order 공개 조회에 기대 예약 항목과 실제 검증 반영

### 참고 문서

O3, A2, A6, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/order/api/response/GetPaymentOrderRes.java`
- `src/main/java/com/ecommerce/project/order/internal/application/GetPaymentOrderApiImpl.java`
- `src/main/java/com/ecommerce/project/order/internal/application/GetPayableOrderApiImpl.java`
- `src/test/java/com/ecommerce/project/order/internal/application/GetPayableOrderApiImplTest.java`
- `src/test/java/com/ecommerce/project/order/GetPayableOrderApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/order/OrderPaymentApiIntegrationTest.java`

### 자세한 설명

GetPaymentOrderRes에 기대 예약 확인용 OrderItem ID·Variant ID·수량 목록을 추가하고 Order 루트 잠금 상태에서 구성한다. 이 계약의 소비자·테스트를 같은 커밋에서 갱신한다.

GetPayableOrderApi는 소유권·주문 기한과 실제 예약 결과를 확인하고 기존 예약 완료 true 상수를 제거한다. Payment 전체 이력 검증은 결제 흐름이 담당하며 Order 조회 API가 Payment API를 재귀 호출하지 않게 한다. 결제 처리 경로는 Order 잠금·정보 조회와 Payment 검증 후 Inventory 확인을 구분해 잠금 역순을 만들지 않는다.

실제 RESERVED 누락·CONFIRMED·RELEASED·정상 상태와 Order 항목 반환 계약을 검증한다.

### Commit

- `feat: 주문 공개 조회에 기대 예약 항목과 실제 예약 검증 반영`

## SUB-TASK-003. 결제 생성의 전체 결제 이력·예약 검증

### 참고 문서

Y3, I3, A4, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/CreatePaymentUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/CreatePaymentUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/payment/CreatePaymentIntegrationTest.java`

### 자세한 설명

결제 생성은 Order 잠금 후 전체 Payment 이력을 ID 순서로 잠그고 기존 계획의 DONE·IN_PROGRESS·UNKNOWN 차단 조건과 실제 예약을 확인한다. ACCEPTED 주문만으로 예약 완료를 추론하지 않는다.

Order·기존 Payment 잠금과 기본 조건 검증 → 신규 Payment INSERT·flush → Inventory 잠금·실제 예약 검증 순서로 구성한다. 마지막 예약 검증 실패 시 신규 Payment를 포함해 전체 롤백하고 PG를 호출하지 않는다. Order 루트가 같은 주문의 추가 Payment 생성을 직렬화한다.

DONE 이력·예약 미완료 거절, 유효한 생성, 예약 검증 실패 후 Payment 미저장 및 기존 권한·금액·기한 검증을 확인한다.

### Commit

- `feat: 결제 생성에 전체 이력과 실제 예약 검증 적용`

## SUB-TASK-004. 결제 재시도의 전체 결제 이력·예약 검증

### 참고 문서

Y3, I3, A4, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/RetryPaymentUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/RetryPaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/RetryPaymentValidationTest.java`
- `src/test/java/com/ecommerce/project/payment/RetryPaymentIntegrationTest.java`

### 자세한 설명

기존 Payment의 종료 상태와 전체 결제 이력을 검증한 뒤 실제 RESERVED 예약을 확인한다. 기존 Order.READY만으로 예약 상태를 보장한다는 주석·조건을 제거하며 이름 변경 후에도 ACCEPTED만으로 예약 상태를 추론하지 않는다. DONE·IN_PROGRESS·UNKNOWN이 있는 주문이나 예약 미완료 주문의 재시도를 거절한다.

Order → 기존 Payment → 신규 Payment INSERT·flush → Inventory 검증 순서를 지킨다. 실패 시 신규 시도를 롤백하며 원본 Payment와 이력은 보존한다. 성공하면 기존 정책대로 새 PG 주문번호·멱등키를 만든다.

재시도 허용·차단 상태, 실제 예약 누락·종료 상태와 원본 이력 보존을 단위·통합 테스트한다.

### Commit

- `feat: 결제 재시도에 실제 예약과 전체 이력 검증 적용`

## SUB-TASK-005. 승인 시작의 실제 예약 검증과 잠금 순서

### 참고 문서

Y3, I3, A4, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/ApprovePaymentImplTest.java`

### 자세한 설명

승인 시작은 Order 잠금 → 전체 Payment ID 순서 잠금 → 권한·금액·주문 기한·상태·차단 이력 검증 → Payment 상태 UPDATE·flush → Inventory 실제 예약 검증 순서로 수행한다. 예약 검증 실패 시 Payment 변경과 결제 키 저장을 전체 롤백하고 PG 호출 단계로 진행하지 않는다.

유효한 시작은 IN_PROGRESS를 커밋한 다음 외부 PG를 호출하는 기존 경계를 유지한다. 같은 키 중복 시작·다른 키 거절·기한 경과 거절과 예약 오류 후 상태·키 불변을 검증한다.

### Commit

- `feat: 결제 승인 시작에 실제 예약 검증과 잠금 순서 반영`

## SUB-TASK-006. PG 성공 반영을 Payment와 예약 확정으로 일원화

### 참고 문서

O2, Y3, I3, A4, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/RecoverPaymentUseCaseFacade.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/RecoverPaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/ApprovePaymentIntegrationTest.java`
- `src/test/java/com/ecommerce/project/payment/RecoverPaymentIntegrationTest.java`

### 자세한 설명

PG 성공 시 Payment.complete와 전체 예약 확정을 같은 트랜잭션으로 실행하고 Order의 접수 상태를 유지한다. 이 커밋에서는 기존 이름 READY를 사용하며 SUB-TASK-007에서 최종 이름 ACCEPTED로 전환한다. 기존 MarkOrderPaidApi 호출을 제거한다. 일반 승인·복구·PG 조회 성공은 같은 반영 경로를 사용한다.

Order → Payment → Inventory 잠금과 트랜잭션 밖 PG 호출을 유지한다. DONE 재통지·지연 결과는 예약을 다시 확정하지 않는다. 확정 중 실패하면 Payment.DONE까지 롤백하고 기존 복구·실패 단계 ERROR 로그를 유지한다. 환불·결제 성공 후 취소는 추가하지 않는다.

정상 성공·중복 성공·확정 실패 롤백·복구 재반영을 검증한다. 구 PAID 타입은 다음 Sub-Task에서 전체 소비자와 함께 제거하며 이 커밋에서 미사용 API를 새 흐름에 연결하지 않는다.

### Commit

- `refactor: PG 성공을 Payment 완료와 예약 확정으로 일원화`

## SUB-TASK-007. 주문 접수 상태를 ACCEPTED로 변경하고 PAID 제거

### 참고 문서

O2, O3, Y3, A2, A6, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/domain/Order.java`
- `src/main/java/com/ecommerce/project/order/internal/domain/OrderStatus.java`
- `src/main/java/com/ecommerce/project/order/internal/application/CreateOrderUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/order/internal/persist/OrderRepository.java`
- `src/main/java/com/ecommerce/project/order/internal/application/ExpireOrderUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/order/internal/application/CancelOrderUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/order/internal/application/GetPayableOrderApiImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/CreatePaymentUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/RetryPaymentUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseImpl.java`
- `.agents/infos/domain/order/internal-object.md`
- `.agents/infos/domain/order/usecase.md`
- `.agents/infos/domain/payment/usecase.md`
- `src/main/java/com/ecommerce/project/order/api/MarkOrderPaidApi.java`
- `src/main/java/com/ecommerce/project/order/internal/application/MarkOrderPaidApiImpl.java`
- `src/main/java/com/ecommerce/project/order/api/response/PaymentOrderStatus.java`
- `src/main/java/com/ecommerce/project/order/internal/application/PrepareOrderPaymentResultApiImpl.java`
- `src/main/java/com/ecommerce/project/order/internal/application/ApplyOrderPaymentResultApiImpl.java`
- `src/main/java/com/ecommerce/project/order/api/request/ApplyOrderPaymentResultReq.java`
- `src/main/java/com/ecommerce/project/order/api/response/ApplyOrderPaymentResultRes.java`
- `src/main/java/com/ecommerce/project/order/api/response/PrepareOrderPaymentResultRes.java`
- `src/test/java/com/ecommerce/project/order/internal/domain/OrderTest.java`
- `src/test/java/com/ecommerce/project/order/OrderPaymentApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/order/OrderModuleBoundaryTest.java`

### 자세한 설명

사용자가 결정한 주문 상태 이름은 ACCEPTED(접수됨)이다. Order.READY를 ACCEPTED로 변경하고 생성 기본값, 공개 상태 DTO, 상태 switch, 취소·만료·결제 가능 조건, 만료 후보 쿼리, 응답과 모든 직접 소비자·테스트 준비 데이터를 같은 커밋에서 갱신한다. Payment.READY는 승인 전 결제를 뜻하므로 변경하지 않는다.

승인된 선행 TASK-007은 이 이름 변경 전의 주문 생성을 다룬다. TASK-007을 다시 수정하지 않고 이 Sub-Task에서 주문 생성까지 일괄 전환한다. 도메인 원문 수정안은 `notes/order-status-accepted.patch`에 있으며 문서 원문 적용도 이 커밋 범위에 포함한다. 실제 코드 전환 후 상태 집합은 ACCEPTED/CANCELLED/EXPIRED다.

Order.pay/PAID와 MarkOrderPaid 계약·구현·전용 모델을 전체 참조 확인 후 제거한다. ApplyOrderPaymentResultApi 등의 PAID 입력·반환 분기도 정리하되 CANCELLED·EXPIRED 처리는 유지한다.

모든 상태 switch·응답 매핑·소비자·fixture를 rg로 추적해 같은 커밋에서 수정한다. READY → ACCEPTED 변경·PAID 제거와 직접 소비자 수정은 컴파일 호환을 위해 한 커밋으로 묶는다. DONE이 있는 ACCEPTED 주문은 추가 결제·재시도·취소·만료를 차단하고, CONFIRMED 예약만으로도 신규 결제 대상으로 판단하지 않는다.

Order 상태 전이·협력 API 계약·DONE 차단 회귀·모듈 경계를 검증한다. 성공 여부를 별도 Order 필드에 다시 저장하지 않는다.

### Commit

- `refactor: 주문 접수 상태를 ACCEPTED로 변경하고 PAID 제거`

## SUB-TASK-008. 기존 PAID 주문의 스키마·데이터 전환

### 참고 문서

O2, Y3, A8, A9, T1

### 변경 대상

- `src/main/resources/db/migration/V11__remove_paid_order_status.sql`
- `src/test/java/com/ecommerce/project/order/OrderPaidMigrationIntegrationTest.java`

### 자세한 설명

V11에서 주문 상태 이름과 PAID 데이터 전환을 함께 처리한다. PAID와 DONE Payment·전체 CONFIRMED 예약의 대응을 먼저 검사하고 정합한 PAID를 ACCEPTED로 전환한다. 기존 Order.READY도 ACCEPTED로 전환하고 CHECK 제약을 ACCEPTED/CANCELLED/EXPIRED로 갱신한다. Payment.READY는 변경하지 않는다.

누락·중복 성공 등 모순은 보고하고 결제 성공이나 예약 확정을 임의로 보충하지 않는다. 기존 Payment·예약·금액을 보존한다. 빈 DB와 V8에서 상품 상태 변경 마이그레이션을 거친 업그레이드를 MySQL로 검증한다. 재고 총량 변환은 포함하지 않는다. 버전 충돌은 실행 전에 재확인한다.

### Commit

- `feat: PAID 주문 상태의 검증된 데이터 전환 추가`

## SUB-TASK-009. 결제 성공·추가 결제·주문 종료의 경쟁 회귀 검증

### 참고 문서

O3, Y3, A8, T1

### 변경 대상

- `src/test/java/com/ecommerce/project/payment/PaymentApprovalConcurrencyIntegrationTest.java`
- `src/test/java/com/ecommerce/project/order/CancelOrderTransactionIntegrationTest.java`
- `src/test/java/com/ecommerce/project/payment/CreatePaymentIntegrationTest.java`
- `src/test/java/com/ecommerce/project/payment/RetryPaymentIntegrationTest.java`

### 자세한 설명

MySQL에서 승인↔주문 취소 경쟁과 성공 결과 중복 반영을 제어한다. Order → Payment → Inventory 순서와 한쪽 상태만 커밋되는 결과를 확인한다.

DONE+ACCEPTED의 추가 결제·재시도·취소·만료 차단, 확정 실패 전체 롤백, 이미 DONE인 결과의 재확정 방지를 통합 검증한다. DONE+ACCEPTED가 만료 후보 조회에 포함되어도 종료 처리는 건너뛰는지 확인한다. 관련 결제·Order 협력 API 회귀 테스트와 빌드를 수행한다.

### Commit

- `test: 결제 완료 일원화와 주문 종료 경쟁 회귀 검증`

## 최종 검증 조건

- [ ] PG 성공 시 Payment DONE·예약 CONFIRMED·Order ACCEPTED가 되고 후속 처리 실패 시 전체 롤백된다.
- [ ] 주문 상태는 ACCEPTED/CANCELLED/EXPIRED이며 Order.READY·PAID·MarkOrderPaid 참조가 남지 않는다. Payment.READY는 유지하고 ACCEPTED만으로 결제·예약 상태를 추론하지 않는다.
- [ ] 실제 예약이 미완료인 주문은 신규 결제·재시도를 거부한다. DONE이 있는 주문은 추가 결제·재시도·취소·만료를 거부한다.
- [ ] V11은 기존 Order.READY와 정합한 PAID를 ACCEPTED로 전환하고 이상 데이터를 임의 보완하지 않는다. Payment.READY는 유지한다. MySQL 경쟁·API 계약·결제 회귀 테스트와 빌드가 통과한다.

