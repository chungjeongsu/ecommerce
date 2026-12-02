---
name: api-interface-convention
description: 모듈이 외부에 공개하는 API 인터페이스와 계약 규칙을 정의한다.
---

# API Contract

## 1. 명명

- 인터페이스 이름은 `{ActionName}Api` 형식을 사용한다.
- 하나의 API는 하나의 공개 행위를 표현한다.
- 내부 구현 절차나 Repository 조회 목적의 메서드를 공개하지 않는다.

## 2. 기본 구조

- 공개 인터페이스는 모듈의 `api` 패키지에 둔다.
- 입력은 `request`, 반환값은 `response` 모델을 사용한다.
- 계약은 행위, 입력 조건, 반환 결과와 실패 가능성을 표현한다.

```text
{module}/api/
└─ {ActionName}Api.java
```

```java
public interface InventoryApi {

    ReservationRes reserve(ReserveReq request);
}
```

- API 인터페이스는 Entity, Repository, JPA Entity를 직접 의존하지 않는다.
- 다른 모듈은 API 인터페이스만 참조하고 `internal` 패키지를 참조하지 않는다.

## 관련 문서

- [`api.md`](api.md)
- [`Request.md`](Request.md)
- [`Response.md`](Response.md)
- [`ApiImpl.md`](../application/ApiImpl.md)
