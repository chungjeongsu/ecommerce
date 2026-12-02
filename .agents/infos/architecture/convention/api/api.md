---
name: api-convention
description: API 계층의 역할과 세부 컨벤션 문서의 진입점을 정의한다.
---

# API

## 목적

`api` 패키지는 모듈이 다른 모듈에 제공하는 정보와 행위의 공개 계약을 둔다.

API 사용자는 모듈 내부의 Entity, Repository, 영속성 모델과 구현 방식을 알지 않아도 계약만으로 기능을 사용할 수 있어야 한다.

## 구조

```text
{module}/api/
├─ {ActionName}Api.java
├─ request/
│  └─ ...Req.java
└─ response/
   └─ ...Res.java
```

## 기본 원칙

- API 인터페이스는 `api` 패키지에 둔다.
- 입력 모델은 `request`, 반환 모델은 `response`에 둔다.
- Request와 Response는 모듈 간 통신을 위한 공개 계약 모델이다.
- API는 모듈 내부의 조회 방법과 상태 변경 절차를 노출하지 않는다.
- 다른 모듈의 Entity, Value Object, Repository를 API 모델로 직접 노출하지 않는다.
- Application Command·Result와 필요에 따라 분리한다.
- 모듈 내부 Request/Response와 외부 시스템 Request/Response를 재사용하지 않는다.
- 계약에 불필요한 내부 상태와 영속성 정보를 포함하지 않는다.
- API 구현체와 API Facade는 `internal/application`에 둔다.

## 세부 문서

- [`Contract.md`](Contract.md): 공개 API 인터페이스와 계약 예시
- [`Request.md`](Request.md): API 입력 모델 예시
- [`Response.md`](Response.md): API 반환 모델 예시
- [`ApiImpl.md`](../application/ApiImpl.md): API 구현체 예시
- [`ApiFacade.md`](../application/ApiFacade.md): API Facade 예시
