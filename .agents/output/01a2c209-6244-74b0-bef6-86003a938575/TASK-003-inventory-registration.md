# 판매 시작과 분리된 재고 등록 구현 계획

## 작업 정보

- task_id: TASK-003
- depends_on: [TASK-002]
- branch_name: v1/feat/refactor-new-domain-rule-task-003
- worktree: .worktree/01a2c209-6244-74b0-bef6-86003a938575/task-003

## 목적

활성 판매자가 미삭제 상품의 Variant에 수량 10을 등록하면 Inventory는 CLOSED로 생성되고 수량 10을 보존한다. 판매를 시작하려면 별도로 재개를 요청한다.

## 작업 범위

CreateInventoryUseCase 및 재고 생성 계약을 변경한다. 생성 후 자동 판매 시작·상품 복구를 하지 않는다.

## 참고 문서

- 문서 Key의 경로: [참고 문서](notes/references.md)
- 선행 필독: [변경 분석과 공통 구현 규칙](notes/change-analysis.md)
- 이 Task의 근거: I3, P3, A4, A6, A8, T1

## SUB-TASK-001. 미삭제 대상 잠금 검증과 CLOSED 생성

### 참고 문서

I3, P3, A4, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/domain/Inventory.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/CreateInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/result/CreateInventoryResult.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/CreateInventoryUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/domain/InventoryTest.java`

### 자세한 설명

공개 Product 잠금 검증 API를 호출한 뒤 활성 판매자·소유권과 Product/Variant 미삭제를 검증한다.
Product 루트를 보유한 같은 트랜잭션에서 중복 확인·Inventory 삽입을 수행한다.
Inventory 기본 팩토리 상태를 CLOSED로 바꾸고 생성에서 variantActive에 따른 분기를 없앤다.
0 수량도 CLOSED로 등록한다. 중복은 Product 루트 조율과 기존 uk_inventory_variant로 보호한다.

기존 ACTIVE 재고가 필요한 테스트는 Root의 resume()을 명시적으로 호출해 준비한다. 
삭제 대상은 생성도 자동 복구도 하지 않으며 저장소 호출 이전에 실패한다.

### Commit

- `feat: 재고 등록을 종료 상태로 시작하도록 변경`

## SUB-TASK-002. 생성 API와 삭제 경쟁 통합 검증

### 참고 문서

I3, A7, A8, T1

### 변경 대상

- `src/test/java/com/ecommerce/project/inventory/CreateInventoryApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/inventory/CreateInventoryDeletionConcurrencyIntegrationTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/persist/InventoryRepositoryTest.java`
- `src/main/java/com/ecommerce/project/inventory/internal/presentation/response/CreateInventoryRes.java`

### 자세한 설명

HTTP 응답의 CLOSED·수량을 검증하고 생성만 한 재고는 신규 예약이 불가한지 확인한다. 
두 트랜잭션으로 동일 Variant 중복 생성 및 Product/Variant 삭제와 생성 경쟁을 제어한다. 
삭제가 먼저 잠금을 확보하면 생성이 실패하고, 
생성이 먼저 완료하면 뒤따르는 삭제가 재고를 마감해야 한다(삭제 유스케이스 완성 후 TASK-005에서 최종 검증).
여기서는 Product 루트 잠금과 삭제 상태 재확인을 직접 검증한다.

### Commit

- `test: 재고 등록 상태와 중복 생성 경쟁 검증`

## 최종 검증 조건

- [ ] 생성 재고는 상품 상태와 무관하게 항상 CLOSED이며 입력 수량과 식별자를 보존한다.
- [ ] 삭제 Product/Variant·비활성 판매자·소유권 불일치·중복 생성을 거부한다.
- [ ] 생성 단위/API/MySQL 경쟁 테스트 및 기본 상태 변경 영향을 받는 기존 테스트와 빌드가 통과한다.

