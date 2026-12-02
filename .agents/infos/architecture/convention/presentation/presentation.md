---
name: presentation-convention
description: Presentation 계층의 역할과 세부 컨벤션 문서의 진입점을 정의한다.
---

# Presentation

## 목적

`internal/presentation`은 HTTP, Scheduler, Listener 등의 외부 입력을 Application 실행으로 연결하는 진입점이다.

Presentation은 진입점과 외부 통신 모델을 관리하며, 도메인 규칙과 유스케이스 흐름을 직접 구현하지 않는다.

## 구조

```text
{module}/internal/presentation/
├─ controller/
├─ request/
├─ response/
├─ scheduler/
├─ listener/
└─ ...
```

## 공통 원칙

- 실제 실행 흐름이 있을 때만 Controller·Scheduler·Listener·Consumer를 생성한다.
- 진입점은 Application UseCase를 호출한다.
- Request는 Command로, Result는 Response로 변환한다.
- 요청 DTO의 기본 형식 검증은 Presentation에서 수행한다.
- Presentation은 Domain, Persist, Infra를 직접 호출하지 않는다.
- Domain Entity나 Persist Entity를 외부에 직접 반환하지 않는다.
- 실행 흐름의 기술적 예외 처리와 재시도 정책은 해당 진입점의 책임으로 분리한다.

## 세부 문서

- [`Controller.md`](Controller.md): HTTP Controller 예시
- [`Request.md`](Request.md): Presentation 입력 모델 예시
- [`Response.md`](Response.md): Presentation 출력 모델 예시
- [`EntryPoint.md`](EntryPoint.md): Scheduler·Listener·Consumer 예시
- Presentation은 Domain, Persist, Infra를 직접 호출하지 않는다.
- Controller에서 Repository를 직접 호출하지 않는다.
- Presentation 모델을 Application, Domain, Persist의 공용 모델로 사용하지 않는다.
