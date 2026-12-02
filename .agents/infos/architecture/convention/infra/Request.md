---
name: infra-request-convention
description: 외부 시스템 요청 모델의 명명과 기본 구조를 정의한다.
---

# Infra Request

## 1. 명명

- 이름은 `{ActionName}Req` 형식을 사용한다.
- 외부 시스템별 Request 모델을 분리한다.
- API·Presentation Request와 재사용하지 않는다.

## 2. 기본 구조

- 외부 시스템이 요구하는 요청 형식만 포함한다.
- `record`처럼 불변 구조로 사용한다.
- 외부 시스템의 JSON 필드명과 내부 Application 모델을 분리한다.

```java
public record PgApprovalReq(
        String paymentKey,
        String orderId,
        long amount
) {
}
```

Request 생성과 직렬화는 Infra Client의 책임이다.

## 관련 문서

- [`infra.md`](infra.md)
- [`Client.md`](Client.md)
- [`Response.md`](Response.md)
