---
name: infra-convention
description: Infra 계층의 역할과 세부 컨벤션 문서의 진입점을 정의한다.
---

# Infra

## 목적

`internal/infra`는 애플리케이션과 외부 시스템 사이의 기술적 통신을 담당한다.

외부 시스템의 요청·응답과 기술적 오류를 Application이 사용할 수 있는 형태로 변환한다.

도메인 규칙과 유스케이스 흐름은 Infra에 두지 않는다.

## 구조

```text
{module}/internal/infra/
├─ request/
├─ response/
├─ client/
└─ ...
```

## 공통 원칙

- 외부 시스템마다 Client와 통신 모델을 분리한다.
- 외부 시스템의 Request/Response는 시스템별로 분리한다.
- 외부 시스템의 JSON 구조와 기술 오류를 Infra 바깥으로 노출하지 않는다.
- Application의 Command/Result와 API·Presentation 모델을 외부 모델로 재사용하지 않는다.
- 외부 시스템 호출 결과를 사용하는 유스케이스 흐름은 Application이 조합한다.
- Infra는 Domain Entity의 불변식을 대신하지 않는다.

## 세부 문서

- [`Client.md`](Client.md): 외부 Client 구현 예시
- [`Request.md`](Request.md): 외부 요청 모델 예시
- [`Response.md`](Response.md): 외부 응답 모델과 오류 변환 예시
