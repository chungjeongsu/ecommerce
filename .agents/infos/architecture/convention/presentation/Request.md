---
name: presentation-request-convention
description: HTTP 입력 Request 모델의 명명과 기본 구조를 정의한다.
---

# Presentation Request

## 1. 명명

- 이름은 `{ActionName}Req` 형식을 사용한다.
- 모델은 `internal/presentation/request`에 둔다.
- API·Infra Request와 재사용하지 않는다.

## 2. 기본 구조

- HTTP 입력을 표현하는 불변 모델로 작성한다.
- 기본 형식 검증은 Bean Validation으로 수행한다.
- Request를 Domain Entity나 Persist Entity로 사용하지 않는다.
- UseCase 호출 전에 Application Command로 변환한다.

```java
public record CreateProductReq(
        @NotBlank String name,
        String description
) {
}
```

## 관련 문서

- [`presentation.md`](presentation.md)
- [`Controller.md`](Controller.md)
- [`Response.md`](Response.md)
