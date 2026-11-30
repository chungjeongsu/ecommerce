---
name: architecture-index
description: 아키텍처 문서의 전체 목차와 어디에 배치할지·어떻게 구현할지에 대한 기준을 정의한다.
---

# Architecture

아키텍처 문서는 모듈과 디렉터리를 어디에 배치하는지와 각 계층을 어떻게 구현하는지를 분리해 관리한다.

## 어디에 배치하는가 (Where)

- [`module/architecture-directory.md`](module/architecture-directory.md): 모듈과 패키지의 디렉터리 구조
- [`module/spring-modulith.md`](module/spring-modulith.md): 모듈 공개 영역과 의존성 경계

## 어떻게 구현하는가 (How)

- [`convention/api/api.md`](convention/api/api.md): 공개 API
- [`convention/application/application.md`](convention/application/application.md): Application
- [`convention/domain/domain.md`](convention/domain/domain.md): Domain
- [`convention/config/config.md`](convention/config/config.md): Config
- [`convention/persist/persist.md`](convention/persist/persist.md): Persist
- [`convention/infra/infra.md`](convention/infra/infra.md): Infra
- [`convention/presentation/presentation.md`](convention/presentation/presentation.md): Presentation

## 공통 기술 규칙

- [`exception.md`](exception.md): 공통 예외
- [`tool/flyway.md`](tool/flyway.md): 데이터베이스 스키마와 Flyway 마이그레이션
