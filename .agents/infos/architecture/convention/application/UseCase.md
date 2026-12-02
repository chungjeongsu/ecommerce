---
name: application-usecase-convention
description: 계약을 나타내는 UseCase에 대해 정의한다.
---

# UseCase

## 1. 명명

- 이름은 `{ActionName}UseCase` 형식을 사용한다.
- 메서드는 기본적으로 `execute`를 사용한다.
- 입력 타입은 `{ActionName}Command`를 사용한다.
- 반환 타입은 `{ActionName}Result`를 사용한다.

## 2. 기본 구조
- UseCase 인터페이스는 호출 계약만 표현한다.
- 트랜잭션 어노테이션을 기본적으로 인터페이스에 선언하지 않는다.

```java
public interface CreateProductUseCase {

    CreateProductResult execute(CreateProductCommand command);
}
```

## 관련 문서

- [`application.md`](application.md)
- [`Command.md`](Command.md)
- [`Result.md`](Result.md)
- [`UseCaseImpl.md`](UseCaseImpl.md)
- [`UseCaseFacade.md`](UseCaseFacade.md)
