---
name: order
description: Order 도메인 문서의 구조와 진입점을 정의한다.
---

# Order 도메인

Order의 상세 규칙은 다음 분할 문서를 기준으로 한다.

- [`aggregate-root.md`](order/aggregate-root.md): Order Root Aggregate
- [`internal-object.md`](order/internal-object.md): OrderItem과 OrderStatus
- [`usecase.md`](order/usecase.md): 주문 생성·취소·만료 관련 유스케이스

## 책임

- 주문과 주문 항목 관리
- 주문 당시 상품 정보와 가격 보존
- 주문 상태 전이와 재고 예약 결과 반영
