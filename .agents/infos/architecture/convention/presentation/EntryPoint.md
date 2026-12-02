---
name: presentation-entrypoint-convention
description: Scheduler, Listener와 Consumer 등 비HTTP 실행 진입점의 규칙을 정의한다.
---

# Presentation EntryPoint

## 1. 대상

- `scheduler`: 정해진 시간이나 주기로 UseCase를 호출한다.
- `listener`: 메시지나 애플리케이션 신호를 받아 UseCase를 호출한다.
- `consumer`: 외부 메시지 입력을 받아 UseCase를 호출한다.

## 2. 기본 구조

- 실행 진입점은 `internal/presentation`의 목적별 패키지에 둔다.
- 입력을 Application Command로 변환한 뒤 UseCase를 호출한다.
- 실행 진입점에 도메인 규칙과 유스케이스 흐름을 직접 작성하지 않는다.
- 기술적 예외 처리와 재시도 정책은 진입점의 책임으로 분리한다.
- 실행 방식이 달라도 동일한 UseCase를 재사용한다.

```text
Scheduler / Listener / Consumer
              ↓
           UseCase
              ↓
           Domain
```

## 관련 문서

- [`presentation.md`](presentation.md)
- [`Controller.md`](Controller.md)
