---
name: application-convention
description: Application 계층의 역할과 세부 컨벤션 문서의 진입점을 정의한다.
---

# Application

## 목적

`application`은 외부 진입점을 유스케이스 실행으로 연결하고 Domain, Persist, Infra와 다른 모듈의 공개 API를 조합하는 계층이다.

Application은 도메인 불변식을 직접 소유하지 않고, 도메인 객체의 행위와 외부 조건 확인 순서를 관리한다.

## 구조

```text
{module}/internal/application/
├─ {ActionName}ApiFacade.java       # 필요한 경우에만 둔다
├─ {ActionName}ApiImpl.java         # 공개 API 구현
├─ {ActionName}UseCaseFacade.java   # 필요한 경우에만 둔다
├─ {ActionName}UseCaseImpl.java     # UseCase 구현
├─ usecase/
│  └─ {ActionName}UseCase.java
├─ command/
│  └─ {ActionName}Command.java
└─ result/
   └─ {ActionName}Result.java
```

실제 기능에 필요하지 않은 패키지나 Facade를 형식적으로 생성하지 않는다.

## 실행 흐름

공개 API 실행은 `Request → ApiImpl → Response`를 기본으로 한다.

내부 UseCase 실행은 `Command → UseCaseImpl → Result`를 기본으로 한다.

여러 Application 행위나 외부 호출의 순서 조정이 필요할 때만 각각 `ApiFacade` 또는 `UseCaseFacade`를 추가한다.

## 공통 원칙

- Application은 Domain, Persist, Infra와 다른 모듈의 공개 API를 조합한다.
- Aggregate 내부 불변식은 Domain 객체에 위임한다.
- 다른 모듈의 `internal` 패키지에는 의존하지 않는다.
- 트랜잭션은 해당 실행 흐름을 소유한 Impl 또는 Facade 중 한 곳에서 관리한다.
- Request·Response는 공개 API 모델이고, Command·Result는 Application 내부 모델이다.
- Facade는 실행 순서와 경계 조정만 담당하고 도메인 규칙을 구현하지 않는다.

## 세부 문서

### API

- [`Contract.md`](../api/Contract.md): 공개 API 인터페이스와 계약
- [`Request.md`](../api/Request.md): API 입력 모델
- [`Response.md`](../api/Response.md): API 반환 모델
- [`ApiImpl.md`](ApiImpl.md): API 구현체의 구체적인 구현 예시
- [`ApiFacade.md`](ApiFacade.md): API Facade의 구체적인 구현 예시

### UseCase

- [`UseCase.md`](UseCase.md): UseCase 인터페이스
- [`Command.md`](Command.md): UseCase 입력 모델
- [`Result.md`](Result.md): UseCase 결과 모델
- [`UseCaseImpl.md`](UseCaseImpl.md): UseCase 구현체의 구체적인 구현 예시
- [`UseCaseFacade.md`](UseCaseFacade.md): UseCase Facade의 구체적인 구현 예시
