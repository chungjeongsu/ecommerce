---
name: inventory-aggregate-root
description: Inventory Root Aggregate의 속성, 규칙 및 행위별 적용 규칙을 정의한다.
---

# Inventory

## 책임

- Variant별 판매 시작·중지와 총 재고·가용 재고 관리
- 주문별 재고 예약 관리
- 예약 수량의 확보·확정·해제
- 재고 상태와 예약 생명주기 관리

## 관계

- Variant는 판매 대상의 옵션 조합과 가격을 관리하고, Inventory는 해당 Variant의 판매 접수 여부·수량·예약 생명주기를 관리한다.
- Variant와 Inventory는 1:1로 연결하며, Inventory는 Product Aggregate에 포함하지 않는 별도 Aggregate다. Inventory 생성 전 Variant는 존재할 수 있지만 신규 주문을 받을 수 없다. Product·Variant의 상태는 삭제 여부만 나타내며, 판매 접수 여부는 InventoryStatus가 결정한다.

## 속성

- id(Long)
- variantId(Long)
- totalQuantity(int)
- status(InventoryStatus)
- reservations(List<InventoryReservation>)

## 규칙

- [INV-AGG-001] 재고 수량은 음수가 될 수 없다.
- [INV-AGG-004] 예약 중 수량은 `RESERVED` 상태인 InventoryReservation 수량의 합으로 계산한다.
- [INV-AGG-005] `CONFIRMED`와 `RELEASED` 상태의 예약은 예약 중 수량에 포함하지 않는다.
- [INV-AGG-006] 배정 수량은 `RESERVED`와 `CONFIRMED` 수량의 합이며 총 재고를 초과할 수 없다.
- [INV-AGG-007] 가용 재고는 총 재고에서 배정 수량을 뺀 값이다. `RELEASED` 수량은 배정 수량에서 제외한다.
- [INV-AGG-008] 동일 주문에서 동일 Inventory를 중복 예약할 수 없다.
- [INV-AGG-009] 예약이 존재하는 Inventory는 삭제할 수 없다.
- [INV-AGG-010] 예약 수량 계산·초과 검증·예약 저장은 동시성 상황에서도 원자적으로 처리한다.
- [INV-AGG-011] 예약 생성 시 `totalQuantity`는 유지하고 예약 중 수량에 `RESERVED` 예약 수량을 포함한다.
- [INV-AGG-012] 예약 해제 시 예약 중 수량에서 제외하지만 `totalQuantity`는 변경하지 않는다.
- [INV-AGG-013] 예약 확정 시 예약을 `RESERVED → CONFIRMED`로 전환한다. 출고를 다루지 않는 현재 범위에서는 확정 수량도 계속 배정되어 있으므로 총 재고와 가용 수량은 확정 전후에 동일하다.
- [INV-AGG-014] 신규 판매 접수 여부는 InventoryStatus로 관리하고, 품절 여부는 가용 수량으로 판단한다. 수량이 남아 있어도 판매를 중지할 수 있으며, `ACTIVE`여도 가용 수량이 부족하면 예약을 거절한다.
- [INV-AGG-015] 신규 예약은 `ACTIVE` 상태에서만 생성할 수 있다. 판매 중지와 신규 예약은 같은 Inventory의 상태·수량 검증 및 변경을 원자적으로 처리해 순서를 보장한다.
- [INV-AGG-016] 판매 중지는 `ACTIVE → CLOSING`으로 처리하고 기존 예약이 모두 종료되면 수량과 무관하게 `CLOSED`로 전환한다. 판매 중지는 기존 예약을 취소하지 않는다.
- [INV-AGG-017] 판매 재개는 `CLOSED → ACTIVE`로 처리하며 기존 수량과 예약 이력을 보존한다.

## 행위

### 재고 생성·변경

- INV-AGG-001

### 재고 예약

- INV-AGG-004
- INV-AGG-005
- INV-AGG-006
- INV-AGG-007
- INV-AGG-008
- INV-AGG-010
- INV-AGG-011
- INV-AGG-014
- INV-AGG-015

### 예약 확정

- INV-AGG-004
- INV-AGG-005
- INV-AGG-013

### 예약 해제

- INV-AGG-004
- INV-AGG-005
- INV-AGG-012

### 판매 중지

- INV-AGG-015
- INV-AGG-016

### 판매 재개

- INV-AGG-017

### 재고 삭제

- INV-AGG-009

