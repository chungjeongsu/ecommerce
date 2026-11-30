---
name: inventory-aggregate-root
description: Inventory Root Aggregate의 속성, 규칙 및 행위별 적용 규칙을 정의한다.
---

# Inventory

## 책임

- Variant별 총 재고와 가용 재고 관리
- 주문별 재고 예약 관리
- 예약 재고의 확정 차감과 해제
- 재고 상태와 예약 생명주기 관리

## 관계

- Inventory와 Product는 분리하며, 재고 정합성과 예약 생명주기는 상품 판매 상태와 독립적으로 관리한다.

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
- [INV-AGG-006] 예약 총량은 총 재고를 초과할 수 없다.
- [INV-AGG-007] 가용 재고는 총 재고에서 `RESERVED` 상태 예약 수량을 뺀 값이다.
- [INV-AGG-008] 동일 주문에서 동일 Inventory를 중복 예약할 수 없다.
- [INV-AGG-009] 예약이 존재하는 Inventory는 삭제할 수 없다.
- [INV-AGG-010] 예약 수량 계산·초과 검증·예약 저장은 동시성 상황에서도 원자적으로 처리한다.
- [INV-AGG-011] 예약 생성 시 `totalQuantity`는 유지하고 예약 중 수량에 `RESERVED` 예약 수량을 포함한다.
- [INV-AGG-012] 예약 해제 시 예약 중 수량에서 제외하지만 `totalQuantity`는 변경하지 않는다.
- [INV-AGG-013] 예약 확정 시 확정 수량만큼 `totalQuantity`를 차감한 뒤 예약을 `CONFIRMED` 상태로 변경한다.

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

### 예약 확정

- INV-AGG-004
- INV-AGG-005
- INV-AGG-013

### 예약 해제

- INV-AGG-004
- INV-AGG-005
- INV-AGG-012

### 재고 삭제

- INV-AGG-009

