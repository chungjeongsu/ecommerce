---
name: payment-aggregate-root
description: Payment Root Aggregate의 속성, 규칙 및 행위별 적용 규칙을 정의한다.
---

# Payment

## 책임

- 결제 대상 주문과 요청 금액 관리
- 결제 멱등키와 PG 거래 식별 정보 관리
- 결제 승인 상태 전이 관리
- 승인 결과와 결과 불확실 상태 관리
- 결제 결과에 따른 주문·재고 후속 처리의 기준 제공

## 관계

- Payment는 PG 통신 결과와 결제 상태의 생명주기를 관리하며 Order와 Inventory를 직접 소유하지 않는다.

## 속성

- id(Long)
- orderId(Long)
- amount(long)
- status(PaymentStatus)
- pgOrderId(String)
- pgPaymentKey(String)
- pgApprovalIdempotencyKey(String)
- createdAt(LocalDateTime)
- expiresAt(LocalDateTime)

## 규칙

- [PAY-AGG-001] 결제마다 고유한 식별자와 멱등키를 가진다.
- [PAY-AGG-002] 하나의 Order에 여러 Payment가 존재할 수 있으므로 Application은 Payment마다 고유한 `pgOrderId`를 생성해 전달한다.
- [PAY-AGG-003] `pgOrderId`는 Toss PG에 전달하는 가맹점 주문번호이며 다른 Payment와 중복할 수 없다.
- [PAY-AGG-004] Application은 PG 승인 요청 재시도를 위한 `pgApprovalIdempotencyKey`를 Payment마다 생성해 전달한다.
- [PAY-AGG-005] 결제 요청 금액은 0 이상이어야 한다.
- [PAY-AGG-006] 결제 생성 시각과 만료 시각은 외부에서 전달받으며, 만료 시각은 생성 시각보다 이후여야 한다.
- [PAY-AGG-008] 동일 결제에 대한 중복 승인을 방지한다.
- [PAY-AGG-009] 결과가 불확실한 결제를 임의로 실패 처리하지 않는다.

## 행위

### 결제 생성

- PAY-AGG-001
- PAY-AGG-002
- PAY-AGG-003
- PAY-AGG-004
- PAY-AGG-005
- PAY-AGG-006

### 결제 승인 결과 반영

- PAY-AGG-008
- PAY-AGG-009
