---
name: order-internal-object
description: Order Aggregate 내부 객체의 속성, 규칙 및 행위별 적용 규칙을 정의한다.
---

# Order Internal Object

## OrderItem

### 속성

- id(Long)
- orderId(Long)
- variantId(Long)
- productName(String)
- optionCombination(String)
- unitPrice(long)
- quantity(int)

### 규칙

- [ORD-OBJ-001] 주문 항목의 수량은 1개 이상 100개 이하여야 한다.
- [ORD-OBJ-002] 주문 당시 단가와 주문 항목 금액은 `long`으로 관리한다.
- [ORD-OBJ-003] 주문 항목 금액은 주문 당시 단가와 수량을 곱해 계산한다.
- [ORD-OBJ-004] 주문 당시 상품명, 옵션 조합, 단가와 수량을 직접 보존한다.
- [ORD-OBJ-005] Order 생성 후 Variant, 상품명, 옵션 조합, 단가와 수량을 변경할 수 없다.

### 행위

#### 주문 항목 생성

- ORD-OBJ-001
- ORD-OBJ-002
- ORD-OBJ-003
- ORD-OBJ-004

#### 주문 항목 변경 방지

- ORD-OBJ-005

## OrderStatus

### 값

- ACCEPTED (접수됨)
- CANCELLED
- EXPIRED

### 규칙

- [ORD-OBJ-006] 주문 생성과 재고 예약이 같은 트랜잭션에서 처리되므로 영속 상태로 `CREATED`를 저장하지 않는다.
- [ORD-OBJ-007] 접수된 주문은 ACCEPTED 상태이며 취소·만료 조건을 충족하면 `CANCELLED` 또는 `EXPIRED`로 전이한다. 결제 성공 후에도 ACCEPTED를 유지하며 결제 완료 여부는 해당 주문의 Payment 중 `DONE`이 있는지로 판단한다.
- [ORD-OBJ-008] 재고 예약 실패 시 Order를 저장하지 않고 전체 트랜잭션을 롤백한다.

### 행위

#### 주문 상태 변경

- ORD-OBJ-006
- ORD-OBJ-007
- ORD-OBJ-008
