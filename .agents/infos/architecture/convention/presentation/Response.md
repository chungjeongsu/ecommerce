---
name: presentation-response-convention
description: HTTP 출력 Response 모델의 명명과 Result 변환 규칙을 정의한다.
---

# Presentation Response

## 1. 명명

- 이름은 `{ActionName}Res` 형식을 사용한다.
- 모델은 `internal/presentation/response`에 둔다.
- API·Infra Response와 재사용하지 않는다.

## 2. 기본 구조

- 외부에 반환할 정보만 포함한다.
- Application Result를 Response로 변환한다.
- Domain Entity와 Persist Entity를 직접 반환하지 않는다.
- HTTP 상태 코드와 응답 형식은 Controller가 결정한다.

```java
public record CreateProductRes(
        Long productId,
        String name
) {

    public static CreateProductRes from(final CreateProductResult result) {
        return new CreateProductRes(result.productId(), result.name());
    }
}
```

## 관련 문서

- [`presentation.md`](presentation.md)
- [`Controller.md`](Controller.md)
- [`Request.md`](Request.md)
