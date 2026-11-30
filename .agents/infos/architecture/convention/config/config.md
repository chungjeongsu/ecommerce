---
name: config-convention
description: Config 계층의 역할과 세부 컨벤션 문서의 진입점을 정의한다.
---

# Config

## 목적

`internal/config`는 모듈 실행에 필요한 설정값과 Spring Bean 구성을 둔다.

Config는 설정과 Bean 조립만 담당한다.

도메인 규칙, 유스케이스 흐름과 외부 시스템 호출 로직은 Config에 두지 않는다.

## 구조

```text
{module}/internal/config/
├─ {Purpose}Properties.java
├─ {Purpose}Config.java
└─ ...
```

## 공통 원칙

- 모듈 전용 설정은 해당 모듈의 `internal/config`에 둔다.
- 모듈 간 공유가 필요한 설정은 `global/config`에 둔다.
- 설정 목적이 다른 경우 Properties와 Configuration을 분리한다.
- 설정값은 목적별 접두사와 불변 객체로 관리한다.
- Bean 생성 메서드에 유스케이스나 도메인 로직을 넣지 않는다.
- 실행 환경별 구현이 필요할 때만 Profile을 사용한다.
- 설정 클래스에서 다른 모듈의 `internal` 구현을 직접 조합하지 않는다.

## 세부 문서

- [`Properties.md`](Properties.md): 설정값 바인딩과 검증 예시
- [`Configuration.md`](Configuration.md): Bean 구성과 Profile 예시
