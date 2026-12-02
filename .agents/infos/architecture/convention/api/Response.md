---
name: api-response-convention
description: 공개 API의 반환 Response 모델 구조와 Application Result 변환 규칙을 정의한다.
---

# API Response

## 1. 명명

- 이름은 `{ActionName}Res` 형식을 사용한다.
- 하나의 Response는 하나의 공개 API 행위 결과에 대응한다.
- 성공과 실패의 구조가 다르면 별도 Response 타입으로 분리할 수 있다.

## 2. 기본 구조

- Response 모델은 모듈의 `api/response` 패키지에 둔다.
- `record`처럼 생성 후 변경할 수 없는 구조로 사용한다.
- 공개 계약에 필요한 최소 정보만 포함한다.
- Domain Entity, Persist Entity, Repository를 반환하지 않는다.

```text
{module}/api/
└─ response/
   └─ {ActionName}Res.java
```

## 명명

- 이름은 `{ActionName}Res` 형식을 사용한다.
- 하나의 Response는 하나의 공개 API 행위 결과에 대응한다.
- 성공과 실패의 구조가 다르면 별도 Response 타입으로 분리할 수 있다.

## 구조

생성 후 변경할 수 없는 구조를 우선 사용한다.

```java
public record ReservationRes(
        Long reservationId,
        Long inventoryId,
        int quantity
) {
}
```

```java
private ReservationRes toResponse(final Reservation reservation) {
    return ReservationRes.from(reservation);
}
```

Application Result와 API Response의 변환은 ApiImpl에서 수행한다.

## 관련 문서

- [`api.md`](api.md)
- [`Contract.md`](Contract.md)
- [`Request.md`](Request.md)
- [`Result.md`](../application/Result.md)
- [`ApiImpl.md`](../application/ApiImpl.md)
- [`presentation.md`](../presentation/presentation.md)
