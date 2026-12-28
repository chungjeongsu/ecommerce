---
name: order-usecase
description: Order 유스케이스의 규칙 및 행위별 적용 규칙을 정의한다.
---

# Order UseCase

## 규칙

- [ORD-UC-001] 구매자만 주문을 생성할 수 있다.
- [ORD-UC-002] 주문자는 존재하는 사용자여야 한다.
- [ORD-UC-003] 동일 사용자는 서로 다른 주문에서 같은 Variant를 반복 주문할 수 있다.
- [ORD-UC-004] 판매 중인 상품의 Variant만 주문할 수 있다.
- [ORD-UC-005] 상품 정보와 가격을 조회해 주문 당시 정보를 담은 OrderItem을 생성한다.
- [ORD-UC-006] 주문 내 재고 예약은 원자적으로 모두 성공하거나 모두 실패해야 한다.
- [ORD-UC-007] 재고 예약 성공 시 Order를 `READY` 상태로 저장한다.
- [ORD-UC-008] 재고 예약 실패 시 Order를 저장하지 않고 전체 트랜잭션을 롤백한다.
- [ORD-UC-009] 부족한 모든 Variant의 식별자, 상품명과 옵션 조합을 결합한 표시 이름, 요청 수량과 가용 수량을 Result 목록으로 반환한다.
- [ORD-UC-010] 품절 여부를 Variant 상태로 저장하지 않고 Inventory 조회 결과로 표현한다.
- [ORD-UC-011] 재고 부족은 일반 예외 응답과 분리된 주문 생성 실패 Result·Response로 반환한다.
- [ORD-UC-012] 재고 상태와 주문 요청이 충돌한 경우 HTTP `409 CONFLICT`를 반환한다.
- [ORD-UC-013] 주문 생성 UseCase의 성공·실패 결과는 Sealed Interface 다형성으로 표현한다.
- [ORD-UC-014] `CreateOrderSuccessResult`는 생성된 주문 식별자를 포함한다.
- [ORD-UC-015] `CreateOrderFailureResult`는 부족한 모든 Variant의 정보를 포함한다.
- [ORD-UC-016] Application은 Result를 반환하고 HTTP Response를 직접 생성하지 않는다.
- [ORD-UC-017] Presentation은 성공 Result를 `CreateOrderRes`, 실패 Result를 `CreateOrderFailureRes`로 변환한다.

- [ORD-UC-018] 구매자만 자신의 주문을 취소할 수 있다.
- [ORD-UC-019] 결제 진행 중이거나 결과가 `UNKNOWN`이면 주문을 취소·종료하지 않는다.

- [ORD-UC-020] 주문의 만료 시각(`Order.expiresAt`)에 도달한 주문만 만료할 수 있다.
- [ORD-UC-021] 현재 시각은 Application에서 Domain으로 전달한다.
- [ORD-UC-022] 해당 주문의 전체 결제 이력 중 `IN_PROGRESS`, `UNKNOWN`, `DONE` 상태가 하나라도 있으면 주문 만료 시각이 지나도 주문을 만료하지 않는다. 차단 상태가 없으면 `READY` 결제의 개별 만료 시각과 무관하게 주문을 만료할 수 있다. 결제 이력이 없거나 `ABORTED`, `EXPIRED` 이력이 있는 것은 주문 만료를 막지 않는다
- [ORD-UC-023] 만료된 주문의 재고 예약을 `RELEASED`로 전환한다.
- [ORD-UC-024] 주문의 만료 시각(`Order.expiresAt`)에 도달한 주문은 Scheduler를 통해 주기적으로 만료 처리할 수 있다.

- [ORD-UC-025] Product 또는 Variant가 변경·삭제되어도 기존 OrderItem에 보존한 상품 정보는 변경하지 않는다.
- [ORD-UC-026] 주문 항목 변경은 지원하지 않는다.
- [ORD-UC-027] 변경이 필요하면 결제 전에 기존 Order를 취소하고 새로운 Order를 생성한다.
- [ORD-UC-028] Order가 `READY` 상태인 동안 모든 주문 항목의 InventoryReservation은 `RESERVED` 상태를 유지해야 한다.
- [ORD-UC-029] 주문 취소·만료 시 해당 주문의 모든 InventoryReservation을 `RELEASED`로 변경한다. 주문 상태 변경과 전체 예약 해제는 하나의 트랜잭션으로 처리하며, 하나라도 실패하면 전체를 롤백한다.

## 행위

### CreateOrderUseCase

- ORD-UC-001
- ORD-UC-002
- ORD-UC-003
- ORD-UC-004
- ORD-UC-005
- ORD-UC-006
- ORD-UC-007
- ORD-UC-008
- ORD-UC-009
- ORD-UC-010
- ORD-UC-011
- ORD-UC-012
- ORD-UC-013
- ORD-UC-014
- ORD-UC-015
- ORD-UC-016
- ORD-UC-017
- ORD-UC-028

### CancelOrderUseCase

- ORD-UC-018
- ORD-UC-019
- ORD-UC-028
- ORD-UC-029

### ExpireOrderUseCase

- ORD-UC-020
- ORD-UC-021
- ORD-UC-022
- ORD-UC-023
- ORD-UC-024
- ORD-UC-028
- ORD-UC-029

### UpdateOrderItemUseCase

- ORD-UC-025
- ORD-UC-026
- ORD-UC-027
