---
name: order-aggregate-root
description: Order Root Aggregate의 속성, 규칙 및 행위별 적용 규칙을 정의한다.
---

# Order

## 책임

- 주문자와 주문 항목 관리
- 주문 당시 상품 정보와 가격 보존
- 주문 총액 관리
- 주문 상태 전이와 취소·만료 판단
- 주문 생성 중 재고 예약 결과 반영

## 관계

- OrderItem은 주문 당시 상품명, 옵션 조합, 단가와 수량을 직접 보존하므로 Product와 Variant의 생명주기와 분리한다.

## 속성

- id(Long)
- orderCode(UUID)
- buyerId(Long)
- status(OrderStatus)
- items(List<OrderItem>)
- createdAt(LocalDateTime)
- expiresAt(LocalDateTime)

## 규칙

- [ORD-AGG-001] 하나 이상의 OrderItem을 포함해야 한다.
- [ORD-AGG-002] 하나의 Order에 동일한 Variant를 중복해서 포함할 수 없다.
- [ORD-AGG-003] 주문 항목 컬렉션은 Order 생성 후 추가·삭제·교체할 수 없다.
- [ORD-AGG-004] 주문 총액은 저장하지 않고 각 OrderItem 금액의 합으로 계산한다.
- [ORD-AGG-005] 내부 주문 식별자 `id`는 Long 형태로 관리한다.
- [ORD-AGG-006] 외부에 노출하는 `orderCode`는 UUID 형태로 고유해야 하며 생성 후 변경할 수 없다.
- [ORD-AGG-007] 주문 생성 시각과 만료 시각은 외부에서 전달받고, 만료 시각은 생성 시각보다 이후여야 한다.
- [ORD-AGG-008] 주문 내 재고 예약은 모두 성공하거나 모두 실패해야 한다.
- [ORD-AGG-009] 결제 진행 중이거나 결과가 `UNKNOWN`이면 주문을 임의로 만료하거나 종료할 수 없다.

## 행위

### 주문 생성

- ORD-AGG-001
- ORD-AGG-002
- ORD-AGG-004
- ORD-AGG-005
- ORD-AGG-006
- ORD-AGG-007
- ORD-AGG-008

### 주문 항목 변경 방지

- ORD-AGG-003

### 주문 취소·만료

- ORD-AGG-009
