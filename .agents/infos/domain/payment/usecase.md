---
name: payment-usecase
description: Payment 유스케이스의 규칙 및 행위별 적용 규칙을 정의한다.
---

# Payment UseCase

## 규칙

- [PAY-UC-001] 구매자만 결제를 요청할 수 있다.
- [PAY-UC-002] Payment 생성은 Order 도메인이 아니라 Payment 도메인의 UseCase가 담당한다.
- [PAY-UC-003] OrderApi를 통해 결제 대상 주문의 상태·총액·재고 예약 완료 여부를 확인한다.
- [PAY-UC-004] 결제 대상 Order가 존재해야 한다.
- [PAY-UC-005] 재고 예약이 완료된 주문만 결제할 수 있다.
- [PAY-UC-006] 결제 요청 금액은 Order 총액과 일치해야 한다.
- [PAY-UC-007] 완료·취소·만료된 주문은 결제할 수 없다.
- [PAY-UC-008] 동일한 Order에 `DONE` 상태의 Payment가 있으면 새로운 Payment를 생성할 수 없다.
- [PAY-UC-009] 검증이 완료된 Payment는 `READY` 상태로 저장한다.
- [PAY-UC-010] Payment 생성 후 `orderId`, `amount`, `pgOrderId`, `pgApprovalIdempotencyKey`, `expiresAt`은 변경할 수 없다.

- [PAY-UC-011] 동일 결제에 대한 중복 승인을 방지해야 한다.
- [PAY-UC-012] 외부 PG 호출 중 DB 트랜잭션을 유지하지 않는다.
- [PAY-UC-013] `READY` Payment를 `IN_PROGRESS`로 변경하고 커밋한 뒤 외부 PG를 호출한다.
- [PAY-UC-014] `READY → IN_PROGRESS` 전이 시 외부에서 전달받은 `pgPaymentKey`를 저장하며 저장한 값은 변경할 수 없다.
- [PAY-UC-015] PG 승인 결과의 금액과 Payment에 저장된 금액이 일치하는지 확인한다.
- [PAY-UC-016] 금액이 일치하지 않으면 Payment를 `DONE`으로 반영하지 않고 결제 정합성 오류로 처리한다.
- [PAY-UC-017] 결제 상태의 최종 기준은 PG 결과로 판단한다.
- [PAY-UC-018] PG 결과를 확인할 수 없으면 `UNKNOWN`으로 관리한다.
- [PAY-UC-019] PG 승인 성공 결과 반영은 하나의 트랜잭션으로 처리한다.
- [PAY-UC-020] Payment는 Order와 Inventory의 내부 구현을 직접 참조하지 않는다.
- [PAY-UC-021] Order와 Inventory의 공개 API를 통해 후속 상태 변경을 요청한다.
- [PAY-UC-022] 후속 상태 변경 중 하나라도 실패하면 결과 반영 트랜잭션 전체를 롤백한다.
- [PAY-UC-023] 로컬 결과 반영 트랜잭션이 실패하면 `paymentId`, `orderId`, `pgOrderId`, `pgPaymentKey`, PG 상태와 실패 단계를 포함한 `ERROR` 로그를 남긴다.
- [PAY-UC-024] 로컬 트랜잭션 실패만으로 Payment를 `ABORTED`로 변경하지 않는다.
- [PAY-UC-025] Scheduler는 PG 상태를 재조회한 뒤 확인된 결과에 따라 Order와 Inventory 후속 처리를 재시도한다.
- [PAY-UC-026] PG 승인 최종 실패 결과 반영도 하나의 트랜잭션으로 처리한다.
- [PAY-UC-027] 주문 취소 또는 예약 해제 중 하나라도 실패하면 결과 반영 트랜잭션 전체를 롤백한다.

- [PAY-UC-028] Payment 상태 변경 트랜잭션을 PG 호출 전에 커밋하고, PG 결과 반영은 별도 트랜잭션으로 처리한다.
- [PAY-UC-029] ApprovePaymentUseCaseFacade는 트랜잭션 경계와 PG 호출 순서를 조정한다.
- [PAY-UC-030] ApprovePaymentUseCaseImpl은 Payment 검증·상태 변경·결과 반영을 수행한다.
- [PAY-UC-031] PgClient는 외부 PG 연동 계약이다.
- [PAY-UC-032] PG별 구현체는 `TossPgClientImpl`처럼 PgClient를 구현한다.

- [PAY-UC-033] `UNKNOWN` 결제는 동일한 `paymentKey`, `pgOrderId`, `amount`, `pgApprovalIdempotencyKey`를 사용해 승인 API를 재호출한다.
- [PAY-UC-034] 동일 멱등키의 승인 재호출은 중복 승인을 발생시키지 않아야 한다.
- [PAY-UC-035] 재호출 결과가 처리 중이면 PG 조회 또는 Webhook으로 최종 결과를 확인한다.
- [PAY-UC-036] 최종 결과 확인 전 결제를 임의로 실패 처리하지 않는다.
- [PAY-UC-037] Payment가 `UNKNOWN`인 동안 Order는 `READY`를 유지한다.
- [PAY-UC-038] Payment가 `UNKNOWN`인 동안 Inventory의 `RESERVED` 예약은 유지한다.
- [PAY-UC-039] Payment 결과가 확정되기 전에는 Order 만료와 Inventory 예약 해제를 수행하지 않는다.
- [PAY-UC-040] Webhook으로 받은 PG 결과도 동일한 Payment 상태 전이 규칙을 사용한다.
- [PAY-UC-041] 이미 최종 상태인 Payment에 동일하거나 늦게 도착한 결과는 후속 처리를 반복하지 않는다.
- [PAY-UC-042] Webhook API는 PG에서 전달되는 모든 Webhook 이벤트를 수신한다.
- [PAY-UC-043] 이벤트별 상세 처리 규칙과 지원 범위는 별도 요구사항으로 정의할 때 확정한다.
- [PAY-UC-044] Webhook 수신 시 서명을 검증하고 검증된 이벤트만 기록·처리 대상으로 삼는다.

- [PAY-UC-045] 기존 Payment가 `EXPIRED` 또는 재시도할 수 없는 종료 상태여야 한다.
- [PAY-UC-046] Order가 `READY` 상태이고 InventoryReservation이 `RESERVED` 상태여야 한다.
- [PAY-UC-047] 동일한 Order에 `DONE` 상태의 Payment가 없어야 한다.
- [PAY-UC-048] 기존 Payment를 재사용하지 않고 새로운 Payment를 생성한다.
- [PAY-UC-049] 새로운 `pgOrderId`와 `pgApprovalIdempotencyKey`를 생성한다.
- [PAY-UC-050] 새 Payment의 결제 성공 시 기존 Order의 예약을 확정한다.
- [PAY-UC-051] 기존 Payment의 이력은 변경하지 않고 보존한다.

- [PAY-UC-052] Scheduler가 결제 기한이 지난 Order와 Payment를 조회한다.
- [PAY-UC-053] 현재 시각은 Application에서 Domain으로 전달한다.
- [PAY-UC-054] `READY` Payment는 자신의 만료 시각(`Payment.expiresAt`)에 도달하면 `EXPIRED`로 전환할 수 있다. 연결된 주문을 만료하는 경우에는 자신의 만료 시각과 무관하게 해당 주문의 모든 `READY` Payment를 함께 `EXPIRED`로 전환한다.
- [PAY-UC-055] `IN_PROGRESS` 또는 `UNKNOWN` Payment는 PG API로 현재 상태를 조회한다.
- [PAY-UC-056] PG 조회 결과가 결제 성공(`DONE`)이면 일반 승인 성공 흐름과 동일하게 처리한다.
- [PAY-UC-057] PG 조회 결과가 최종 실패(`ABORTED`)이면 일반 승인 실패 흐름과 동일하게 처리한다.
- [PAY-UC-058] `IN_PROGRESS` 또는 `UNKNOWN` Payment는 PG가 결제 만료를 확인한 경우에만 `EXPIRED`로 전환한다. `READY` Payment의 만료에는 PG 확인을 요구하지 않는다.
- [PAY-UC-059] PG 결과가 불명확하면 Payment, Order, InventoryReservation 상태를 유지한다.
- [PAY-UC-060] 주문의 만료 시각에 도달하고 해당 주문의 전체 결제 이력에 `IN_PROGRESS`, `UNKNOWN`, `DONE` 상태가 없으면 Order를 `EXPIRED`로 전환하고, 모든 `READY` Payment를 `EXPIRED`로, InventoryReservation을 `RELEASED`로 변경한다. 기존 `ABORTED`, `EXPIRED` 결제 이력은 변경하지 않는다. Payment 자신의 기한 도달에 따른 만료만으로 Order를 자동 만료하지 않는다.
- [PAY-UC-061] Payment, Order, Inventory의 상태 변경은 하나의 트랜잭션으로 처리한다.
- [PAY-UC-062] 로컬 후속 처리 실패 시 PG가 이미 `DONE`이면 승인 재요청이 아니라 결과 반영 트랜잭션을 재시도한다.
- [PAY-UC-063] PG 승인 성공 시 Payment를 `DONE`으로 변경하고 Order를 `PAID`로 반영한 뒤 Inventory 예약을 확정한다.
- [PAY-UC-064] PG 승인 최종 실패 시 Payment를 `ABORTED`로 변경하고 Order를 `CANCELLED`로 반영한 뒤 Inventory 예약을 해제한다.

## 행위

### CreatePaymentUseCase

- PAY-UC-001
- PAY-UC-002
- PAY-UC-003
- PAY-UC-004
- PAY-UC-005
- PAY-UC-006
- PAY-UC-007
- PAY-UC-008
- PAY-UC-009
- PAY-UC-010

### ApprovePaymentUseCase

- PAY-UC-011
- PAY-UC-012
- PAY-UC-013
- PAY-UC-014
- PAY-UC-015
- PAY-UC-016
- PAY-UC-017
- PAY-UC-018
- PAY-UC-019
- PAY-UC-020
- PAY-UC-021
- PAY-UC-022
- PAY-UC-023
- PAY-UC-024
- PAY-UC-025
- PAY-UC-026
- PAY-UC-027

### ApprovePaymentUseCaseFacade

- PAY-UC-028
- PAY-UC-029
- PAY-UC-030
- PAY-UC-031
- PAY-UC-032

### RecoverPaymentUseCase

- PAY-UC-033
- PAY-UC-034
- PAY-UC-035
- PAY-UC-036
- PAY-UC-037
- PAY-UC-038
- PAY-UC-039
- PAY-UC-040
- PAY-UC-041
- PAY-UC-042
- PAY-UC-043
- PAY-UC-044

### RetryPaymentUseCase

- PAY-UC-045
- PAY-UC-046
- PAY-UC-047
- PAY-UC-048
- PAY-UC-049
- PAY-UC-050
- PAY-UC-051

### ExpirePaymentUseCase

- PAY-UC-052
- PAY-UC-053
- PAY-UC-054
- PAY-UC-055
- PAY-UC-056
- PAY-UC-057
- PAY-UC-058
- PAY-UC-059
- PAY-UC-060
- PAY-UC-061
- PAY-UC-062
- PAY-UC-063
- PAY-UC-064
