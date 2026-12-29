---
name: inventory
description: Inventory 도메인 문서의 구조와 진입점을 정의한다.
---

# Inventory 도메인

Inventory의 상세 규칙은 다음 분할 문서를 기준으로 한다.

- [`aggregate-root.md`](inventory/aggregate-root.md): Inventory Root Aggregate
- [`internal-object.md`](inventory/internal-object.md): InventoryReservation과 상태 객체
- [`usecase.md`](inventory/usecase.md): 재고와 예약 관련 유스케이스

## 책임

- Variant별 판매 시작·중지와 총 재고·가용 재고 관리
- 주문별 재고 예약 관리
- 예약 확정·해제와 재고 상태 전이 관리
