# 고객 확인 단가를 검증하는 주문 생성 구현 계획

## 작업 정보

- task_id: TASK-007
- depends_on: [TASK-006]
- branch_name: v1/feat/refactor-new-domain-rule-task-007
- worktree: .worktree/01a2c209-6244-74b0-bef6-86003a938575/task-007

## 목적

고객이 확인한 단가 10,000원으로 주문했는데 현재가가 12,000원이면 주문과 예약을 만들지 않고 409를 반환한다. 고객이 새 가격을 확인해 재요청하면 전 항목을 다시 검증한다.

## 작업 범위

CreateOrder HTTP 입력부터 Application 검증·상품 잠금·재고 예약까지 변경한다. 현재 재고 부족 실패 Result/Response는 유지한다.

## 참고 문서

- 문서 Key의 경로: [참고 문서](notes/references.md)
- 선행 필독: [변경 분석과 공통 구현 규칙](notes/change-analysis.md)
- 이 Task의 근거: O1, O3, P3, I3, A4, A6, A7, A8, A10, T1

Sub-Task는 아래 순서로 진행한다. 각 구현 커밋에는 해당 행위의 테스트를 포함한다. 타입·공개 계약 변경으로 컴파일이 깨지는 직접 소비자 수정은 같은 커밋에 포함하고, 롤백·동시성 검증은 해당 협력이 연결된 뒤 수행한다.

## SUB-TASK-001. 주문 항목의 고객 확인 단가 입력 계약

### 참고 문서

O3, A4, A7, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/presentation/request/CreateOrderReq.java`
- `src/main/java/com/ecommerce/project/order/internal/application/command/CreateOrderCommand.java`
- `src/main/java/com/ecommerce/project/order/internal/presentation/controller/OrderController.java`
- `src/test/java/com/ecommerce/project/order/internal/presentation/controller/OrderControllerTest.java`

### 자세한 설명

각 Item에 필수·0 이상인 Long expectedUnitPrice를 추가하고 Request → Command 변환에 포함한다. Long을 사용해 누락과 0원을 구분하고 Application 입력에도 같은 유효성 검증을 적용한다.

누락·음수는 HTTP 400, 0원은 유효한 입력으로 처리한다. 기존 주문 생성 소비자·테스트 준비 데이터에 현재 단가를 명시해 계약 변경으로 인한 컴파일·검증 실패를 같은 커밋에서 정리한다. 가격 불일치 판정은 다음 Sub-Task에서 구현한다.

### Commit

- `feat: 주문 항목에 필수 고객 확인 단가 입력 추가`

## SUB-TASK-002. 상품 일괄 잠금과 전 항목 현재 단가 검증

### 참고 문서

O3, P3, I3, A4, A6, A8, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/application/CreateOrderUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/order/internal/exception/OrderErrorCode.java`
- `src/test/java/com/ecommerce/project/order/internal/application/CreateOrderUseCaseImplTest.java`

### 자세한 설명

Product 배치 잠금 API로 요청한 모든 상품을 Product ID 순서로 잠그고 미삭제·현재 단가를 검증한다. 고객 확인 단가가 하나라도 다르면 PRICE_CHANGED BusinessException(제안 HTTP 409)을 반환하며 Order 저장과 ReserveInventoryApi 호출을 모두 수행하지 않는다.

모두 일치하면 서버가 조회한 상품명·옵션·단가로 OrderItem을 구성한다. 요청 단가를 그대로 저장하거나 이미 생성한 주문 금액을 자동 변경하지 않는다. 재요청마다 모든 항목을 새로 조회·비교한다.

처리 순서는 Product 전체 잠금·가격 검증 → Order/OrderItem 저장 → Inventory 순차 잠금·예약이다. saveAndFlush를 상품 잠금보다 먼저 실행하지 않는다. 두 번째 항목만 불일치하는 경우, 전 항목 일치, 0원 및 재요청의 전체 재검증을 단위 테스트한다.

### Commit

- `feat: 상품 잠금 후 주문 전 항목 현재 단가 검증`

## SUB-TASK-003. 주문 HTTP 결과와 저장·예약 원자성 검증

### 참고 문서

O3, I3, A7, A8, T1

### 변경 대상

- `src/test/java/com/ecommerce/project/order/CreateOrderApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/order/CreateOrderTransactionIntegrationTest.java`
- `src/test/java/com/ecommerce/project/order/internal/presentation/controller/OrderControllerTest.java`

### 자세한 설명

단가 누락·음수 400, 가격 불일치 409, 가격이 일치하는 0원·다항목 성공을 검증한다. 가격 변경 오류는 제안한 기존 ErrorResponse 형식을 사용한다.

가격 불일치 시 실제 주문 행·예약이 모두 없는지 확인한다. 가격이 일치해도 재고 부족이면 기존 전체 부족 목록 Result/Response를 유지하고 주문 전체를 롤백한다. 판매 중지에 따른 상태 충돌도 재고 부족 결과와 구분한다. 성공 시 서버 스냅샷과 전체 예약이 함께 저장되는지 검증한다.

### Commit

- `test: 주문 가격 응답과 저장 예약 원자성 검증`

## SUB-TASK-004. 가격 변경·삭제와 주문 생성 경쟁 검증

### 참고 문서

O3, P3, A8, T1

### 변경 대상

- `src/test/java/com/ecommerce/project/order/OrderPriceConcurrencyIntegrationTest.java`

### 자세한 설명

MySQL에서 가격 변경↔주문 생성과 상품 삭제↔주문 생성을 각각 양쪽 순서로 제어한다. 모든 경로가 같은 Product 루트 잠금에 참여하고 Product → Order → Inventory 순서가 지켜지는지 확인한다.

가격 변경이 선행하면 과거 확인 단가 주문을 거절한다. 주문 생성이 선행하면 생성 당시 서버 가격을 보존한다. 삭제가 선행하면 주문을 만들지 않고, 주문이 선행하면 기존 스냅샷·예약을 보존한다. SQL·잠금 대기·최종 주문과 예약 상태를 확인하고 관련 주문 회귀 테스트·빌드를 수행한다.

### Commit

- `test: 가격 변경 및 상품 삭제와 주문 생성 경쟁 검증`

## 최종 검증 조건

- [ ] 단가 누락/음수를 거절하고 하나의 불일치만 있어도 주문 저장·예약을 수행하지 않는다.
- [ ] 모든 가격 일치 시 서버 스냅샷으로 READY 주문과 전체 예약을 원자적으로 생성한다.
- [ ] 재시도마다 모든 가격을 다시 확인하고 기존 재고 부족 Result/Response 및 409 구분을 유지한다.
- [ ] MySQL 가격 변경·삭제 경쟁, 주문 API/트랜잭션 회귀 테스트와 빌드가 통과한다.

