---
name: product-usecase
description: Product 유스케이스의 규칙 및 행위별 적용 규칙을 정의한다.
---

# Product UseCase

## 규칙

- [PRD-UC-001] 요청한 판매자가 상품 등록 권한을 가져야 한다.
- [PRD-UC-002] 같은 판매자가 동일한 상품명을 사용할 수 없다.
- [PRD-UC-003] 논리 삭제된 Product의 상품명도 중복 검사 대상에 포함한다.
- [PRD-UC-004] 요청한 판매자는 활성 판매자이며 해당 Product의 소유자여야 한다.
- [PRD-UC-005] Option 이름은 주문 이력이 있어도 변경할 수 있다. OptionValue 이름은 어떤 Variant에서도 사용하지 않는 경우에만 변경할 수 있다. 과거 주문은 OrderItem 스냅샷을 사용한다.
- [PRD-UC-006] 가격 변경은 신규 주문부터 적용한다.
- [PRD-UC-007] 이미 생성된 OrderItem의 단가와 주문 총액은 재계산하지 않는다.
- [PRD-UC-008] 결제 대기 중인 주문도 주문 생성 당시의 금액으로 결제한다.
- [PRD-UC-009] 재고 예약에는 가격 변경을 반영하지 않는다.
- [PRD-UC-010] Product·Variant 삭제 시 기존 예약을 취소하거나 수량을 변경하지 않는다. 기존 예약의 확정·해제는 계속 처리할 수 있다.
- [PRD-UC-011] Variant 삭제 전 Application은 InventoryApi로 연결된 Inventory의 판매 접수 중지를 요청한다. Inventory는 자기 규칙에 따라 `ACTIVE → CLOSING`으로 전환하고 예약이 없으면 `CLOSED`로 전환한다.
- [PRD-UC-012] 연결된 Inventory가 없으면 재고 마감 없이 논리 삭제할 수 있다. 이미 `CLOSING` 또는 `CLOSED`이면 추가 마감 없이 삭제를 진행할 수 있다.
- [PRD-UC-013] 필요한 Inventory 마감이 실패하면 Product·Variant 삭제를 진행하지 않는다. 기존 예약이 남아 `CLOSING`인 경우는 정상적인 마감 결과이며, `CLOSED`가 될 때까지 삭제를 지연하지 않는다.
- [PRD-UC-014] Product·Variant 논리 삭제와 필요한 Inventory 마감은 하나의 트랜잭션으로 처리하며 하나라도 실패하면 전체를 롤백한다. 관련 흐름은 Product 다음 Inventory 순서로 잠금을 획득하는 등 일관된 순서를 사용하고, 삭제와 재고 생성·판매 재개·신규 예약의 경쟁에서도 삭제된 대상의 신규 판매가 허용되지 않도록 보장한다.
- [PRD-UC-015] Product 삭제는 `DELETED`로의 논리 삭제다. 삭제 전 Application은 해당 Product에 속한 모든 Variant의 Inventory에 마감을 요청한다. Product만 삭제 표시하고 Variant의 개별 삭제 상태는 유지한다.
- [PRD-UC-016] 삭제된 Product와 그 하위 Variant는 신규 주문 및 재고 생성·판매 재개 대상이 될 수 없다. 삭제를 해제해도 자동으로 판매를 재개하지 않는다.
- [PRD-UC-017] Product와 Variant의 물리 삭제 및 영구적인 이력 정리는 현재 범위에서 고려하지 않는다. 논리 삭제된 데이터는 기존 주문·예약·재고 이력 처리에 계속 사용할 수 있다.
- [PRD-UC-018] Variant 삭제는 `DELETED`로의 논리 삭제다. 데이터와 Inventory 연결을 유지하며, 판매 중지는 Variant 상태 변경 대신 Inventory 마감으로 처리한다.
- [PRD-UC-019] Product·Variant가 삭제되면 신규 이용을 거절하되, 기존 주문·예약의 확정·해제와 이력 조회는 삭제 상태로 차단하지 않는다.
- [PRD-UC-020] 판매 접수 여부와 가용 수량은 Inventory가 판단한다. 미삭제 상태인 `ACTIVE` Product·Variant라도 연결된 Inventory가 없거나 판매를 중지했거나 가용 수량이 부족하면 주문할 수 없다.
- [PRD-UC-021] Product·Variant 복구는 자신이 관리하는 삭제 상태만 해제한다. Inventory 상태·수량·예약 이력은 변경하지 않으며, 판매 재개는 별도 Inventory 요청으로 처리한다.
- [PRD-UC-022] 상품 등록 성공 시 요청한 판매자의 Product를 `ACTIVE`(미삭제)로 생성하고 저장한다.
- [PRD-UC-023] 상품 변경 성공 시 요청된 상품 정보를 변경하고 저장한다.
- [PRD-UC-024] Variant 추가 성공 시 해당 Product에 새로운 Variant를 `ACTIVE`(미삭제)로 추가한다. Inventory를 자동으로 생성하거나 판매를 시작하지 않는다.
- [PRD-UC-025] Variant 가격 변경 성공 시 변경된 가격을 저장한다.
- [PRD-UC-026] Variant 복구는 삭제된 Variant만 대상으로 하며 상위 Product가 미삭제 상태여야 한다. 상위 Product를 자동으로 복구하지 않고, 삭제되었으면 먼저 Product 복구를 요구한다.
- [PRD-UC-027] Product 복구 성공 시 Product만 `ACTIVE`(미삭제)로 전환한다. 하위 Variant의 개별 삭제 상태는 유지한다.
- [PRD-UC-028] AddVariantUseCase는 연결된 OptionValue가 해당 Product에 속하는지 확인해야 한다.
- [PRD-UC-029] AddVariantUseCase는 동일한 OptionValue 조합의 Variant가 없는 경우에만 추가할 수 있다. 논리 삭제된 Variant도 중복 검사 대상이며 동일 조합을 다시 사용하려면 기존 Variant를 복구한다.
- [PRD-UC-030] Variant 복구 시 옵션 조합·가격 등의 불변식을 확인한다. 삭제된 Variant의 옵션 조합을 교체하지 않는다.
- [PRD-UC-031] Product 복구는 삭제된 Product만 대상으로 하며, 미삭제 Variant 보유 여부나 재고 수량을 복구 조건으로 요구하지 않는다.
- [PRD-UC-032] Product 복구 시 Product Aggregate의 불변식을 확인한다.
- [PRD-UC-033] Variant 추가는 미삭제 Product에서만 허용하고, 일반 변경·주문 상품 정보 조회에는 미삭제 Product·Variant만 사용할 수 있다. 삭제 데이터는 삭제 대상 확인, 복구, 기존 주문·예약 이력 처리용 조회에서 구분해 접근한다.

## 행위

### CreateProductUseCase

- PRD-UC-001
- PRD-UC-002
- PRD-UC-003
- PRD-UC-022

### UpdateProductUseCase

- PRD-UC-004
- PRD-UC-002
- PRD-UC-003
- PRD-UC-005
- PRD-UC-023
- PRD-UC-033

### AddVariantUseCase

- PRD-UC-004
- PRD-UC-028
- PRD-UC-029
- PRD-UC-024
- PRD-UC-033

### UpdateVariantPriceUseCase

- PRD-UC-004
- PRD-UC-006
- PRD-UC-007
- PRD-UC-008
- PRD-UC-009
- PRD-UC-025
- PRD-UC-033

### DeleteProductUseCase

- PRD-UC-004
- PRD-UC-010
- PRD-UC-012
- PRD-UC-013
- PRD-UC-014
- PRD-UC-015
- PRD-UC-016
- PRD-UC-017
- PRD-UC-019

### DeleteVariantUseCase

- PRD-UC-004
- PRD-UC-010
- PRD-UC-011
- PRD-UC-012
- PRD-UC-013
- PRD-UC-014
- PRD-UC-017
- PRD-UC-018
- PRD-UC-019

### RestoreProductUseCase

- PRD-UC-004
- PRD-UC-021
- PRD-UC-027
- PRD-UC-031
- PRD-UC-032

### RestoreVariantUseCase

- PRD-UC-004
- PRD-UC-021
- PRD-UC-026
- PRD-UC-029
- PRD-UC-030

### 주문용 상품 정보 조회

- PRD-UC-020
- PRD-UC-033
