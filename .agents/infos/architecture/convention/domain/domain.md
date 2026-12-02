---
name: domain-convention
description: 도메인 객체, Aggregate, 불변식과 internal/domain 계층의 코드 작성 규칙을 정의한다.
---

# Domain 코드 컨벤션

## 책임

`internal/domain`은 모듈의 핵심 비즈니스 개념과 그 불변식을 관리한다.

- 도메인 객체의 상태와 행위를 정의한다.
- 객체와 Aggregate의 불변식을 보호한다.
- 상태 변경이 유효한지 객체 내부에서 판단한다.

유스케이스 실행 순서와 트랜잭션은 Application에서, 외부 시스템 연동은 Infra에서, 저장과 조회는 Persist에서 담당한다.

## 구조

```text
{module}/internal/domain/
├─ entity/
├─ vo/
├─ service/
└─ ...
```

실제 책임이 있을 때만 하위 패키지를 생성한다. 도메인 객체 하나를 형식적으로 여러 패키지로 나누지 않는다.

## 도메인 객체 명명

도메인 객체의 이름에는 기술적 역할을 나타내는 접미사를 붙이지 않는다.

- `Entity`, `Vo`, `Service`, `Event` 접미사를 사용하지 않는다.
- 객체가 표현하는 도메인 개념 자체를 이름으로 사용한다.
- 객체의 역할은 패키지와 책임으로 구분한다.

```text
Order
Money
Inventory
OrderCancellationPolicy
PaymentAmountValidator
OrderCancelled
```

## Aggregate와 Root Aggregate

Aggregate는 하나의 일관성 경계로 묶이는 도메인 객체의 집합이다. 외부에서는 Aggregate Root를 통해서만 Aggregate를 사용한다.

- Root Aggregate는 내부 객체의 생성과 변경을 관리한다.
- 외부에서 Aggregate 내부 객체를 직접 변경하지 않는다.
- Aggregate 내부 객체의 식별자나 상태를 외부에 불필요하게 노출하지 않는다.
- Aggregate 간 참조는 내부 객체가 아니라 필요한 식별자나 공개된 행위를 기준으로 한다.
- Aggregate 간 협력과 유스케이스 조합은 Application이 담당한다.

현재 프로젝트의 Root Aggregate와 하위 객체, 생명주기와 관계는 각 도메인의 문서를 기준으로 한다. 도메인 구조를 임의로 추가하거나 변경하지 않는다.

- 객체, 행위, 속성, 불변식, 관계는 [`domain/domain.md`](../../../domain/domain.md)에서 확인한다.
- Aggregate 경계가 불명확하거나 문서와 구현이 다르면 구현 전에 확인한다.

## 불변식 관리

불변식은 적용 범위에 따라 책임을 나눈다.

### 객체 내부 불변식

하나의 Entity나 Value Object만으로 판단할 수 있는 규칙은 해당 객체가 관리한다.

예를 들어 `InventoryReservation`의 상태 전이나 `Money`의 금액 유효성처럼 객체 자체의 상태와 값에 대한 규칙이다.

### Root Aggregate 불변식

Aggregate 내부 여러 객체의 관계를 판단해야 하는 규칙은 Root Aggregate가 관리한다.

예를 들어 `Product`의 `OptionValue`를 `Variant`가 사용 중이면 삭제할 수 없는 규칙은 `Product`가 판단한다.

외부에서 내부 객체를 조합해 이 규칙을 판단하지 않는다.

### 외부 불변식

여러 Aggregate, 저장소 조회, 다른 모듈의 계약이 필요한 규칙은 Application에서 관리한다.

예를 들어 상품명이 이미 존재하는지 확인하는 규칙처럼 하나의 Product 내부만으로 판단할 수 없는 규칙이다.

Application은 필요한 외부 정보를 확인한 뒤 Domain 객체의 행위를 호출한다. Domain 객체가 Repository나 다른 모듈을 직접 호출하지 않는다.

## Entity

- 식별자를 가지고 생명주기 동안 상태가 변경될 수 있는 객체를 둔다.
- Domain Entity의 객체 구조와 행위 예시는 [`entity.md`](entity.md)에서 확인한다.
- 상태 변경은 단순 Setter가 아니라 의미 있는 행위 메서드로 제공한다.
- 행위 메서드는 객체 또는 Aggregate의 불변식을 검증한 뒤 상태를 변경한다.
- 생성 시점부터 유효한 상태를 갖도록 한다.

```java
public class Inventory {

    private Quantity quantity;

    public void reserve(Quantity requested) {
        if (quantity.isLessThan(requested)) {
            throw new InsufficientInventoryException();
        }
        quantity = quantity.subtract(requested);
    }
}
```

## Value Object

- 식별자보다 값 자체가 중요한 개념을 표현한다.
- 불변 객체로 작성한다.
- 값의 유효성 검증과 값에 대한 연산을 객체 내부에 둔다.
- 금액, 수량, 이메일, 식별자, 상태 등 원시 타입만으로 의미가 부족한 개념에 사용한다.

## Domain 규칙 객체

먼저 해당 규칙에 필요한 정보를 가장 많이 가진 Entity, Value Object, Aggregate에 책임을 둔다. 하나의 객체에 자연스럽게 속하지 않고 여러 도메인 객체의 협력이 필요한 순수한 규칙만 Domain 규칙 객체로 분리할 수 있다.

```text
필요한 정보를 가장 많이 가진 객체 확인
        ↓
Entity / VO / Aggregate에 책임 배치
        ↓
어느 객체에도 자연스럽게 속하지 않을 때만
Domain 규칙 객체로 분리
```

- Application의 유스케이스 흐름을 담당하지 않는다.
- Repository, Controller, 외부 API를 호출하지 않는다.
- `Service` 접미사 대신 도메인 역할을 나타내는 명사형 이름을 사용한다.
- `Policy`, `Validator`, `Calculator`, `Rule` 등을 역할명으로 사용할 수 있다.

비즈니스 규칙의 의미와 적용 범위가 불명확하면 Domain 규칙 객체를 임의로 추가하지 않고 도메인 요구사항을 확인한다.

```text
OrderPricingPolicy
OrderCancellationPolicy
InventoryReservationPolicy
PaymentAmountValidator
DiscountCalculator
```

## 설계 원칙

- 규칙이 적용되는 객체에 규칙을 최대한 가깝게 둔다.
- 같은 불변식과 상태 변경 규칙을 여러 계층에 중복 구현하지 않는다.
- 단순 Getter와 Setter만 제공하는 객체가 되지 않도록 한다.
- Aggregate의 생명주기와 불변식이 불명확하면 구현 전에 확인한다.
