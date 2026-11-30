---
name: infra-response-convention
description: 외부 시스템 응답 모델과 기술 오류 변환 규칙을 정의한다.
---

# Infra Response

## 1. 명명

- 이름은 `{ActionName}Res` 형식을 사용한다.
- 외부 시스템별 Response 모델을 분리한다.
- API·Presentation Response와 재사용하지 않는다.

## 2. 기본 구조

- 외부 시스템 응답 형식을 표현한다.
- 외부 JSON 구조를 Infra 밖으로 노출하지 않는다.
- 외부 응답은 Application에서 사용할 결과나 예외로 변환한다.
- 외부 시스템의 HTTP 상태 코드와 기술 오류는 Client 경계에서 변환한다.

```java
public record PgApprovalRes(
        String status,
        String paymentKey,
        long amount
) {
}
```

## 관련 문서

- [`infra.md`](infra.md)
- [`Client.md`](Client.md)
- [`Request.md`](Request.md)
