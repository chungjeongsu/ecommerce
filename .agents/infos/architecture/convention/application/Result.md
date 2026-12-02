---
name: application-result-convention
description: UseCase 실행 결과를 표현하는 Result의 구조와 변환 규칙을 정의한다.
---

# Result

## 1. 명명

- 이름은 `{ActionName}Result` 형식을 사용한다.
- 하나의 Result는 하나의 UseCase 결과를 표현한다.
- 성공과 실패의 구조가 다르면 별도 Result 타입으로 분리한다.
- 여러 결과 유형이 필요한 경우 Sealed Interface를 사용할 수 있다.
- HTTP Response나 외부 시스템 Response를 Result로 사용하지 않는다.

## 2. 기본 구조

- `record`처럼 생성 후 변경할 수 없는 구조로 사용한다.
- UseCase 결과 표현에 필요한 최소 정보만 포함한다.
- Domain Entity, JPA Entity, Persist Entity를 속성으로 포함하지 않는다.
- Repository나 외부 시스템의 Response 타입을 속성으로 포함하지 않는다.

```java
public record CreateProductResult(
        Long productId,
        Long sellerId,
        String name,
        String description,
        ProductStatus status
) {
}
```

## 3. 복합 결과

- 결과 내부의 복합 값이 해당 Result에서만 사용되면 중첩 `record`로 정의할 수 있다.
- 중첩 타입의 이름은 결과 속성의 책임을 표현해야 한다.
- 여러 Result에서 공유하거나 독립적인 의미가 있으면 별도 타입으로 분리한다.

```java
public sealed interface CreateOrderResult
        permits CreateOrderSuccessResult, CreateOrderFailureResult {
}

public record CreateOrderSuccessResult(Long orderId)
        implements CreateOrderResult {
}

public record CreateOrderFailureResult(List<Shortage> shortages)
        implements CreateOrderResult {

    public record Shortage(
            Long variantId,
            int requestedQuantity,
            int availableQuantity
    ) {
    }
}
```

## 관련 문서

- [`application.md`](application.md)
- [`UseCase.md`](UseCase.md)
- [`ApiImpl.md`](ApiImpl.md)
- [`presentation.md`](../presentation/presentation.md)
- [`api.md`](../api/api.md)
