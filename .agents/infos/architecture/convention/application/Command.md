---
name: application-command-convention
description: UseCase 입력을 표현하는 Command의 구조와 변환 규칙을 정의한다.
---

# Command

## 1. 명명
- 이름은 `{ActionName}Command` 형식을 사용한다.
- 하나의 Command는 하나의 UseCase 입력을 표현한다.
- HTTP Request, 외부 시스템 Request, Persist Entity를 Command로 사용하지 않는다.
- Domain Entity, JPA Entity, Persist Entity를 속성으로 포함하지 않는다.
- 다른 Aggregate는 Entity 대신 필요한 값만을 속성으로 한다.
- 복합 입력은 Command 전용 중첩 타입으로 표현할 수 있다.

## 2. 기본 구조
- record 처럼 불변객채로 사용한다.
- 입력 형식과 필수값은 Bean Validation으로 검증한다.

```java
public record CreateProductCommand(
        @NotNull
        Long sellerId,
        @NotBlank
        String name,
        String description
) {
}
```

## 3. 객체 속성 nested record
- Command 내부의 복합 입력이 해당 Command에서만 사용되면 중첩 `record`로 정의한다.
- 중첩 타입의 이름은 입력 책임을 표현해야 한다.
- 여러 Command에서 공유되거나 독립적인 의미가 있으면 별도 타입으로 분리한다.
- 
```java
public record ACommand(
        Long id,
        Item item
) {
    public record Item(
            String name
    ) {}
}
```

## 관련 문서

- [`application.md`](application.md)
- [`UseCase.md`](UseCase.md)
- [`UseCaseImpl.md`](UseCaseImpl.md)
- [`presentation.md`](../presentation/presentation.md)
