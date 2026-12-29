---
name: product
description: Product 도메인 문서의 구조와 진입점을 정의한다.
---

# Product 도메인

Product의 상세 규칙은 다음 분할 문서를 기준으로 한다.

- [`aggregate-root.md`](product/aggregate-root.md): Product Root Aggregate
- [`internal-object.md`](product/internal-object.md): Option, OptionValue, Variant와 삭제 상태 객체
- [`usecase.md`](product/usecase.md): Product 관련 유스케이스

## 책임

- 상품의 기본 정보와 Product·Variant의 논리 삭제·복구 관리
- Option, OptionValue와 Variant 관리
- 주문·재고와 협력하는 상품 유스케이스 제공

## 판매 책임과 삭제 책임

- ProductStatus와 VariantStatus는 `ACTIVE`(미삭제), `DELETED`(논리 삭제)만 표현한다. 판매 여부는 표현하지 않는다.
- Inventory가 판매 접수 여부·수량·예약을 관리한다. 상품·Variant가 미삭제여도 Inventory가 판매를 중지할 수 있다.
- 삭제 요청은 Application이 Inventory 마감과 논리 삭제를 조율한다. 복구는 삭제 상태만 해제하며 판매 재개는 별도 요청으로 처리한다.
