---
name: product-usecase
description: Product 유스케이스의 규칙 및 행위별 적용 규칙을 정의한다.
---

# Product UseCase

## 규칙

- [PRD-UC-001] 요청한 판매자가 상품 등록 권한을 가져야 한다.
- [PRD-UC-002] 같은 판매자가 동일한 상품명을 사용할 수 없다.
- [PRD-UC-003] `STOPPED` Product의 상품명도 중복 검사 대상에 포함한다.
- [PRD-UC-004] 요청한 판매자가 해당 Product의 소유자여야 한다.
- [PRD-UC-005] Option 이름은 주문 이력이 있어도 변경할 수 있다. OptionValue 이름은 어떤 Variant에서도 사용하지 않는 경우에만 변경할 수 있다. 과거 주문은 OrderItem 스냅샷을 사용한다.- [PRD-UC-006] 가격 변경은 신규 주문부터 적용한다.
- [PRD-UC-007] 이미 생성된 OrderItem의 단가와 주문 총액은 재계산하지 않는다.
- [PRD-UC-008] 결제 대기 중인 주문도 주문 생성 당시의 금액으로 결제한다.
- [PRD-UC-009] 재고 예약에는 가격 변경을 반영하지 않는다.
- [PRD-UC-010] 판매 상태 변경 시 기존 재고 예약을 취소하거나 변경하지 않는다.
- [PRD-UC-011] 연결된 Inventory가 있으면 Variant를 `STOPPED`로 전환하기 전에 InventoryApi로 해당 Inventory를 `CLOSING`으로 전환한다.
- [PRD-UC-012] 연결된 Inventory가 없으면 Inventory 전환 없이 Variant를 `STOPPED`로 전환할 수 있다.
- [PRD-UC-013] Inventory가 존재하지만 `CLOSING`으로 전환되지 않으면 Variant를 `STOPPED`로 전환할 수 없다.
- [PRD-UC-014] Variant와 Inventory 상태 변경은 하나의 트랜잭션으로 처리하고, 하나라도 실패하면 전체를 롤백한다.
- [PRD-UC-015] 이력이 있는 Product는 물리 삭제하지 않고 `STOPPED`로 전환한다.
- [PRD-UC-016] `STOPPED` Product는 신규 주문과 재고 예약을 차단하고 기존 이력을 보존한다.
- [PRD-UC-017] Product와 Variant의 물리 삭제 및 아카이빙은 현재 범위에서 고려하지 않는다.
- [PRD-UC-018] 이력이 있는 Variant는 물리 삭제하지 않고 `STOPPED`로 전환한다.
- [PRD-UC-019] `STOPPED` Variant는 신규 주문과 재고 예약을 차단하고 기존 이력을 보존한다.
- [PRD-UC-020] 재고 보유 여부는 Product 상태 전환 조건으로 확인하지 않는다. 실제 주문 가능 여부는 Inventory 도메인이 판단한다.
- [PRD-UC-021] Product와 Variant의 판매 중지는 기존 재고 예약의 확정 및 해제를 방해하지 않는다.
- [PRD-UC-022] 상품 등록 성공 시 요청한 판매자의 Product를 생성하고 저장한다.
- [PRD-UC-023] 상품 변경 성공 시 요청된 상품 정보를 변경하고 저장한다.
- [PRD-UC-024] Variant 추가 성공 시 해당 Product에 새로운 Variant를 추가하고 저장한다.
- [PRD-UC-025] Variant 가격 변경 성공 시 변경된 가격을 저장한다.
- [PRD-UC-026] Variant 상태 변경 성공 시 변경된 상태를 저장한다.
- [PRD-UC-027] Product 판매 재개 성공 시 Product를 `ON_SALE` 상태로 전환하고 저장한다.
- [PRD-UC-028] AddVariantUseCase는 연결된 OptionValue가 해당 Product에 속하는지 확인해야 한다.
- [PRD-UC-029] AddVariantUseCase는 동일한 OptionValue 조합의 Variant가 없는 경우에만 Variant를 추가해야 한다.
- [PRD-UC-030] ChangeVariantStatusUseCase는 Variant의 `ACTIVE ↔ STOPPED` 전이만 허용한다.
- [PRD-UC-031] ResumeProductUseCase는 `ACTIVE` 상태의 Variant가 하나 이상인 경우에만 Product를 재개할 수 있다.
- [PRD-UC-032] ResumeProductUseCase는 Product Aggregate 불변식을 만족하는 경우에만 Product를 재개할 수 있다.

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

### AddVariantUseCase

- PRD-UC-004
- PRD-UC-028
- PRD-UC-029
- PRD-UC-024

### UpdateVariantPriceUseCase

- PRD-UC-004
- PRD-UC-006
- PRD-UC-007
- PRD-UC-008
- PRD-UC-009
- PRD-UC-025

### ChangeVariantStatusUseCase

- PRD-UC-004
- PRD-UC-030
- PRD-UC-010
- PRD-UC-021
- PRD-UC-026

### ChangeVariantStatusUseCaseFacade

- PRD-UC-004
- PRD-UC-030
- PRD-UC-010
- PRD-UC-011
- PRD-UC-012
- PRD-UC-013
- PRD-UC-014
- PRD-UC-021
- PRD-UC-026

### DeleteProductUseCase

- PRD-UC-004
- PRD-UC-010
- PRD-UC-015
- PRD-UC-016
- PRD-UC-017
- PRD-UC-021

### DeleteVariantUseCase

- PRD-UC-004
- PRD-UC-010
- PRD-UC-018
- PRD-UC-019
- PRD-UC-017
- PRD-UC-021

### ResumeProductUseCase

- PRD-UC-004
- PRD-UC-031
- PRD-UC-032
- PRD-UC-020
- PRD-UC-027

### ChangeProductStatusUseCase

- PRD-UC-004
- PRD-UC-010
- PRD-UC-021
