---
name: api-request-convention
description: 공개 API의 입력 Request 모델 구조와 계약 조건 표현 규칙을 정의한다.
---

# API Request

## 1. 명명

- 이름은 `{ActionName}Req` 형식을 사용한다.
- 하나의 Request는 하나의 공개 API 행위에 대응한다.
- HTTP Presentation Request나 외부 시스템 Request를 재사용하지 않는다.

## 2. 기본 구조

- Request 모델은 모듈의 `api/request` 패키지에 둔다.
- `record`처럼 생성 후 변경할 수 없는 구조로 사용한다.
- 공개 계약에 필요한 입력만 포함한다.
- Domain Entity, Persist Entity, Repository를 속성으로 포함하지 않는다.
- 입력 형식과 필수값은 Bean Validation으로 검증한다.

```text
{module}/api/
└─ request/
   └─ {ActionName}Req.java
```

## 명명

- 이름은 `{ActionName}Req` 형식을 사용한다.
- 하나의 Request는 하나의 공개 API 행위에 대응한다.
- 외부 시스템 Request나 HTTP Presentation Request를 재사용하지 않는다.

## 구조

생성 후 변경할 수 없는 구조를 우선 사용한다.

```java
public record ReserveReq(
        @NotNull
        Long variantId,
        @NotNull
        Long orderId,
        @Positive
        int quantity
) {
}
```

형식과 필수값 검증은 API 경계에서 수행할 수 있지만, Domain 불변식과 Application 외부 조건을 Request에 중복 구현하지 않는다.

## 관련 문서

- [`api.md`](api.md)
- [`Contract.md`](Contract.md)
- [`Response.md`](Response.md)
- [`Command.md`](../application/Command.md)
- [`presentation.md`](../presentation/presentation.md)
