---
name: product
description: Product 도메인 문서의 구조와 진입점을 정의한다.
---

# Product 도메인

Product의 상세 규칙은 다음 분할 문서를 기준으로 한다.

- [`aggregate-root.md`](product/aggregate-root.md): Product Root Aggregate
- [`internal-object.md`](product/internal-object.md): Option, OptionValue, Variant와 상태 객체
- [`usecase.md`](product/usecase.md): Product 관련 유스케이스

## 책임

- 상품의 기본 정보와 판매 상태 관리
- Option, OptionValue와 Variant 관리
- 주문·재고와 협력하는 상품 유스케이스 제공
