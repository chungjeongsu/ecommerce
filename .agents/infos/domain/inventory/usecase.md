---
name: inventory-usecase
description: Inventory 유스케이스의 규칙 및 행위별 적용 규칙을 정의한다.
---

# Inventory UseCase

## 규칙

- [INV-UC-001] 요청한 판매자가 재고를 생성할 권한을 가져야 한다.
- [INV-UC-002] 연결된 Variant와 상위 Product가 존재하고 모두 미삭제 상태여야 한다. 삭제되었으면 Inventory 생성을 거절하며 자동으로 복구하지 않는다.
- [INV-UC-003] 하나의 Variant에는 하나의 Inventory만 연결할 수 있다.
- [INV-UC-004] 해당 Variant에 Inventory가 이미 존재하면 새로 생성하지 않고 예외를 반환한다.
- [INV-UC-005] 재고 등록과 판매 시작을 분리한다. Inventory는 수량을 보존한 `CLOSED` 상태로 생성하고, 별도 판매 재개 요청으로 `ACTIVE`로 전환한다. 최초 판매 시작도 판매 재개와 동일한 조건을 검증한다.
- [INV-UC-006] 판매 재개 시 새 Inventory를 생성하지 않고 기존 Inventory를 재사용한다.

- [INV-UC-007] 요청한 판매자가 해당 Inventory를 변경할 권한을 가져야 한다.
- [INV-UC-008] 판매자는 `ACTIVE` 또는 `CLOSED`에서 총 재고 수량을 늘리거나 줄일 수 있다. 수량 정정은 판매 상태를 변경하지 않는다.
- [INV-UC-009] 총 재고를 정정할 때에는 이미 배정된 수량(예약 중 수량과 확정 수량의 합) 이상이어야 한다.
- [INV-UC-010] 재고 감소로 인해 기존 예약을 취소하거나 수량을 변경하지 않는다.

- [INV-UC-011] 신규 예약의 판매 접수 가능 여부는 Inventory 상태로 판단하며, ProductApi로 별도 판매 상태를 확인하지 않는다.
- [INV-UC-012] 연결된 Inventory가 없거나 Inventory가 `CLOSING` 또는 `CLOSED`이면 신규 예약을 생성할 수 없다.
- [INV-UC-013] Inventory는 판매 접수 여부·수량·예약을 관리한다. Product·Variant 상태는 판매 상태가 아닌 삭제 여부이며, ProductApi를 통해 대상의 존재·삭제 여부·판매자 소유권 등 필요한 조건만 확인한다. 삭제된 대상의 복구는 요청하지 않는다.
- [INV-UC-014] `ACTIVE` Inventory만 신규 예약을 생성할 수 있다.
- [INV-UC-015] 하나의 주문에 속한 재고 예약은 모두 성공하거나 모두 실패해야 한다.
- [INV-UC-016] 여러 Inventory 중 하나라도 예약에 실패하면 이미 생성된 해당 주문의 예약을 모두 해제하고 전체 예약을 실패 처리한다.
- [INV-UC-017] 동일 주문·Inventory에 이미 예약이 있으면 중복 예약하지 않고 비즈니스 예외를 반환한다.
- [INV-UC-018] 별도의 멱등키 기반 재처리 규칙은 현재 범위에 포함하지 않는다.

- [INV-UC-019] 결제 최종 성공이 확인된 예약만 확정할 수 있다.
- [INV-UC-020] 확정 처리 후 `CLOSING` Inventory에 `RESERVED` 예약이 남아 있지 않으면 `CLOSED`로 자동 전환한다.

- [INV-UC-021] 주문 취소·만료 또는 결제 최종 실패가 확인된 예약만 해제할 수 있다.
- [INV-UC-022] 결제 진행 중이거나 `UNKNOWN`이면 임의로 예약을 해제할 수 없다.
- [INV-UC-023] 해제 처리 후 `CLOSING` Inventory에 `RESERVED` 예약이 남아 있지 않으면 `CLOSED`로 자동 전환한다.
- [INV-UC-024] 예약 상태 변경과 Inventory 상태 전환은 같은 트랜잭션에서 처리한다.

- [INV-UC-025] Inventory 물리 삭제는 현재 범위에서 고려하지 않는다.
- [INV-UC-026] 판매 중지·운영 종료는 Inventory의 `CLOSING`과 `CLOSED` 상태 전환으로 처리하며, Product나 Variant의 삭제 상태를 변경하지 않는다.

- [INV-UC-027] `CLOSING` 상태에서는 신규 예약을 생성할 수 없다.
- [INV-UC-028] 기존 예약은 결제 결과에 따라 확정하거나 해제한다.
- [INV-UC-029] 예약이 모두 종료되면 현재 재고 수량과 관계없이 `CLOSED`로 전환할 수 있다.
- [INV-UC-030] 이력이 있는 Inventory는 `CLOSED` 상태로 보존한다.

- [INV-UC-031] 요청한 판매자는 해당 Inventory와 연결된 Variant의 소유자여야 한다.
- [INV-UC-032] 판매 재개 시 연결된 Variant와 상위 Product가 모두 미삭제 상태인지 확인한다. 삭제되었으면 재개를 거절하고 먼저 해당 대상을 복구하도록 한다. Inventory 재개 요청으로 다른 Aggregate의 삭제 상태를 변경하지 않는다.
- [INV-UC-033] `CLOSED` Inventory를 `ACTIVE`로 전환한다.
- [INV-UC-034] 기존 재고 수량과 재고 이력을 유지한다.
- [INV-UC-035] 판매 중지·재개 요청은 활성 판매자의 권한과 연결된 Variant의 소유권을 확인한다.
- [INV-UC-036] 판매 중지·재개와 신규 예약은 동일 Inventory에 대한 동시 변경을 직렬화하고, 상태 확인과 변경을 같은 트랜잭션에서 수행한다. 판매 중지가 먼저 완료되면 이후 신규 예약은 거절한다.
- [INV-UC-037] Product·Variant 삭제와 재고 생성·판매 재개 사이에도 동시성을 보장한다. 존재·미삭제 확인 후 삭제된 대상을 재개하거나 새 재고를 생성하는 일이 없도록 동일한 잠금 순서와 트랜잭션 경계를 사용한다. 다른 Aggregate를 변경하지 않는 조회·검증도 필요한 동시성 보호를 수행한다.
- [INV-UC-038] Product·Variant 삭제에 따른 마감 요청은 이미 `CLOSING` 또는 `CLOSED`이면 현재 상태를 유지하고 성공 처리한다. 기존 예약의 확정·해제는 대상 삭제 후에도 허용한다.

## 행위

### CreateInventoryUseCase

- INV-UC-001
- INV-UC-002
- INV-UC-003
- INV-UC-004
- INV-UC-005
- INV-UC-037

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
- INV-UC-036

### ConfirmInventoryReservationUseCase

- INV-UC-019
- INV-UC-020
- INV-UC-038

### ReleaseInventoryReservationUseCase

- INV-UC-021
- INV-UC-022
- INV-UC-023
- INV-UC-024
- INV-UC-038

### DeleteInventoryUseCase

- INV-UC-025
- INV-UC-026

### CloseInventoryUseCase

- INV-UC-035
- INV-UC-036
- INV-UC-027
- INV-UC-028
- INV-UC-038
- INV-UC-029
- INV-UC-030

### ResumeInventoryUseCase

- INV-UC-035
- INV-UC-036
- INV-UC-006
- INV-UC-031
- INV-UC-032
- INV-UC-037
- INV-UC-033
- INV-UC-034
