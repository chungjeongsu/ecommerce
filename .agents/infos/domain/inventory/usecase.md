---
name: inventory-usecase
description: Inventory 유스케이스의 규칙 및 행위별 적용 규칙을 정의한다.
---

# Inventory UseCase

## 규칙

- [INV-UC-001] 요청한 판매자가 재고를 생성할 권한을 가져야 한다.
- [INV-UC-002] 연결된 Variant가 존재해야 한다.
- [INV-UC-003] 하나의 Variant에는 하나의 Inventory만 연결할 수 있다.
- [INV-UC-004] 해당 Variant에 Inventory가 이미 존재하면 새로 생성하지 않고 기존 Inventory를 재사용한다.
- [INV-UC-005] `STOPPED` Variant의 Inventory는 판매 재개를 위해 생성할 수 있으며 `CLOSED` 상태로 시작한다.
- [INV-UC-006] Variant가 `ACTIVE`로 전환되면 기존 Inventory를 `ACTIVE`로 재사용한다.

- [INV-UC-007] 요청한 판매자가 해당 Inventory를 변경할 권한을 가져야 한다.
- [INV-UC-008] 재고 증가는 허용한다.
- [INV-UC-009] 예약 중인 수량보다 적은 총 재고로 변경할 수 없다.
- [INV-UC-010] 재고 감소로 인해 기존 예약을 취소하거나 수량을 변경하지 않는다.

- [INV-UC-011] ProductApi를 통해 Variant의 판매 가능 상태를 확인한다.
- [INV-UC-012] 판매 중지 상품 또는 `STOPPED` Variant에 대한 신규 예약은 생성할 수 없다.
- [INV-UC-013] Inventory는 ProductStatus나 VariantStatus를 직접 참조하지 않는다.
- [INV-UC-014] `ACTIVE` Inventory만 신규 예약을 생성할 수 있다.
- [INV-UC-015] 하나의 주문에 속한 재고 예약은 모두 성공하거나 모두 실패해야 한다.
- [INV-UC-016] 여러 Inventory 중 하나라도 예약에 실패하면 이미 생성된 해당 주문의 예약을 모두 해제하고 전체 예약을 실패 처리한다.
- [INV-UC-017] 동일 주문·주문 항목·Inventory에 이미 예약이 있으면 중복 예약하지 않고 비즈니스 예외를 반환한다.
- [INV-UC-018] 별도의 멱등키 기반 재처리 규칙은 현재 범위에 포함하지 않는다.

- [INV-UC-019] 결제 최종 성공이 확인된 예약만 확정할 수 있다.
- [INV-UC-020] 확정 처리 후 `CLOSING` Inventory에 `RESERVED` 예약이 남아 있지 않으면 `CLOSED`로 자동 전환한다.

- [INV-UC-021] 주문 취소·만료 또는 결제 최종 실패가 확인된 예약만 해제할 수 있다.
- [INV-UC-022] 결제 진행 중이거나 `UNKNOWN`이면 임의로 예약을 해제할 수 없다.
- [INV-UC-023] 해제 처리 후 `CLOSING` Inventory에 `RESERVED` 예약이 남아 있지 않으면 `CLOSED`로 자동 전환한다.
- [INV-UC-024] 예약 상태 변경과 Inventory 상태 전환은 같은 트랜잭션에서 처리한다.

- [INV-UC-025] Inventory 물리 삭제는 현재 범위에서 고려하지 않는다.
- [INV-UC-026] 운영 종료는 `CLOSING`과 `CLOSED` 상태 전환으로 처리한다.

- [INV-UC-027] `CLOSING` 상태에서는 신규 예약을 생성할 수 없다.
- [INV-UC-028] 기존 예약은 결제 결과에 따라 확정하거나 해제한다.
- [INV-UC-029] 예약이 모두 종료되면 현재 재고 수량과 관계없이 `CLOSED`로 전환할 수 있다.
- [INV-UC-030] 이력이 있는 Inventory는 `CLOSED` 상태로 보존한다.

- [INV-UC-031] 요청한 판매자는 해당 Inventory와 연결된 Variant의 소유자여야 한다.
- [INV-UC-032] 연결된 Variant가 `ACTIVE` 상태여야 한다.
- [INV-UC-033] `CLOSED` Inventory를 `ACTIVE`로 전환한다.
- [INV-UC-034] 기존 재고 수량과 재고 이력을 유지한다.

## 행위

### CreateInventoryUseCase

- INV-UC-001
- INV-UC-002
- INV-UC-003
- INV-UC-004
- INV-UC-005
- INV-UC-006

### UpdateInventoryUseCase

- INV-UC-007
- INV-UC-008
- INV-UC-009
- INV-UC-010

### ReserveInventoryUseCase

- INV-UC-011
- INV-UC-012
- INV-UC-013
- INV-UC-014
- INV-UC-015
- INV-UC-016
- INV-UC-017
- INV-UC-018

### ConfirmInventoryReservationUseCase

- INV-UC-019
- INV-UC-020

### ReleaseInventoryReservationUseCase

- INV-UC-021
- INV-UC-022
- INV-UC-023
- INV-UC-024

### DeleteInventoryUseCase

- INV-UC-025
- INV-UC-026

### CloseInventoryUseCase

- INV-UC-027
- INV-UC-028
- INV-UC-029
- INV-UC-030

### ResumeInventoryUseCase

- INV-UC-031
- INV-UC-032
- INV-UC-033
- INV-UC-034
