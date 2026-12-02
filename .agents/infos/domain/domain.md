---
name: domain-index
description: 도메인별 규칙 문서의 구조와 진입점을 정의한다.
---

# Domain

각 도메인의 상세 규칙은 도메인별 분할 문서를 기준으로 한다.

```text
domain/{domain}/
├─ aggregate-root.md
├─ internal-object.md
└─ usecase.md
```

## 도메인 문서

### Product

- [Product 개요](product.md)
- [Product Aggregate Root](product/aggregate-root.md)
- [Product Internal Object](product/internal-object.md)
- [Product UseCase](product/usecase.md)

### Inventory

- [Inventory 개요](inventory.md)
- [Inventory Aggregate Root](inventory/aggregate-root.md)
- [Inventory Internal Object](inventory/internal-object.md)
- [Inventory UseCase](inventory/usecase.md)

### Order

- [Order 개요](order.md)
- [Order Aggregate Root](order/aggregate-root.md)
- [Order Internal Object](order/internal-object.md)
- [Order UseCase](order/usecase.md)

### Payment

- [Payment 개요](payment.md)
- [Payment Aggregate Root](payment/aggregate-root.md)
- [Payment Internal Object](payment/internal-object.md)
- [Payment UseCase](payment/usecase.md)

### User

- [User 개요](user.md)
- [User Aggregate Root](user/aggregate-root.md)
- [User Internal Object](user/internal-object.md)
- [User UseCase](user/usecase.md)

### Settlement

- [Settlement 개요](settlement.md): 현재 모델링 보류

## 문서 책임

- `aggregate-root.md`: Root Aggregate의 속성, 불변식과 행위
- `internal-object.md`: Aggregate 내부 객체와 상태 객체의 속성, 불변식과 행위
- `usecase.md`: 여러 객체·Aggregate·모듈의 협력이 필요한 유스케이스 규칙과 행위
