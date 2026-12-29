---
name: inventory-internal-object
description: Inventory Aggregate 내부 객체의 속성, 규칙 및 행위별 적용 규칙을 정의한다.
---

# Inventory Internal Object

## InventoryReservation

### 속성

- id(Long)
- inventoryId(Long)
- orderId(Long)
- orderItemId(Long)
- quantity(int)
- status(InventoryReservationStatus)

### 규칙

- [INV-OBJ-001] 예약 수량은 1 이상이어야 한다.
- [INV-OBJ-002] 예약 생성 후 주문 식별자와 예약 수량은 변경할 수 없다.
- [INV-OBJ-003] 예약은 Order의 내부 식별자(Long)를 참조하며 외부 주문번호(`orderCode`)는 저장하지 않는다.
- [INV-OBJ-004] 예약 상태는 `RESERVED`, `CONFIRMED`, `RELEASED` 중 하나다.
- [INV-OBJ-005] `RESERVED → CONFIRMED` 또는 `RESERVED → RELEASED` 전이만 허용한다.
- [INV-OBJ-006] `CONFIRMED`, `RELEASED`는 최종 상태다.

### 행위

#### 예약 생성

- INV-OBJ-001
- INV-OBJ-002
- INV-OBJ-003
- INV-OBJ-004

#### 예약 확정

- INV-OBJ-005
- INV-OBJ-006

#### 예약 해제

- INV-OBJ-005
- INV-OBJ-006

## InventoryStatus

### 값

- ACTIVE
- CLOSING
- CLOSED

### 규칙

- [INV-OBJ-007] `ACTIVE`는 판매 접수를 허용하고 입고·조정·신규 예약이 가능한 상태다. 가용 수량이 부족하면 상태가 `ACTIVE`여도 예약할 수 없다.
- [INV-OBJ-008] `CLOSING`은 판매 접수를 중지한 상태로, 신규 예약과 일반적인 재고 변경을 금지하고 기존 예약의 확정·해제만 허용한다.
- [INV-OBJ-009] `CLOSING`에서도 기존 `RESERVED` 예약의 `RELEASED` 전환은 허용한다.
- [INV-OBJ-010] `CONFIRMED` 예약의 취소·재고 복구는 반품·환불에 따른 별도 흐름으로 처리한다.
- [INV-OBJ-011] `CLOSED`는 아직 판매를 시작하지 않았거나 판매 접수를 중지하고 모든 예약이 종료된 상태다. 남은 재고 수량과 예약 이력을 보존한다.
- [INV-OBJ-012] `CLOSED → ACTIVE` 전환은 모든 예약이 종료된 경우 허용한다.
- [INV-OBJ-013] `CLOSED`에서는 총 재고 수량을 정정할 수 있다. 정정 후에도 판매 상태는 `CLOSED`이며 신규 예약·예약 확정·해제는 허용하지 않는다.
- [INV-OBJ-014] `CLOSED`에서 허용하는 상태 변경은 `ACTIVE` 재개뿐이다.
- [INV-OBJ-015] InventoryStatus는 `ACTIVE`, `CLOSING`, `CLOSED` 중 하나다.
- [INV-OBJ-016] Inventory 상태는 `ACTIVE → CLOSING → CLOSED` 전이를 기본으로 하며, 모든 예약이 종료된 `CLOSED`는 `ACTIVE`로 재개할 수 있다.

### 행위

#### 판매 중지·재고 마감

- INV-OBJ-015
- INV-OBJ-016
- INV-OBJ-008
- INV-OBJ-009
- INV-OBJ-011

#### 판매 재개·재고 재개

- INV-OBJ-012
- INV-OBJ-013
- INV-OBJ-014
