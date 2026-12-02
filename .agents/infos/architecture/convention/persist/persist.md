---
name: persist-convention
description: Persist 계층의 역할과 세부 컨벤션 문서의 진입점을 정의한다.
---

# Persist

## 목적

`internal/persist`는 데이터의 저장·조회와 영속성 모델 변환을 담당한다.

Persist의 기술 세부사항은 Application과 Domain에 노출하지 않는다.

## 구조

```text
{module}/internal/persist/
├─ {Name}Entity.java
├─ {Name}Repository.java           # Repository 인터페이스
├─ {Name}RepositoryCustom.java     # 직접 구현이 필요한 경우
├─ {Name}RepositoryImpl.java       # Custom 구현체
└─ ...
```

## 공통 원칙

- 실제 책임이 있을 때만 Entity, Repository, Query 구현을 생성한다.
- JPA Entity와 Repository는 Persist 내부에 둔다.
- Application은 Persist가 제공하는 Repository를 사용하고, Domain은 JPA·JDBC를 알지 않는다.
- 영속성 모델과 Domain 객체가 다르면 변환 책임은 Persist에 둔다.
- Aggregate 변경 조회는 Root와 필요한 내부 객체를 함께 로딩한다.
- 다른 모듈은 해당 모듈의 Persist에 직접 의존하지 않는다.
- 스키마 변경과 Entity 매핑은 [`flyway.md`](../../tool/flyway.md)와 함께 확인한다.

## 세부 문서

- [`Entity.md`](Entity.md): JPA Entity와 Domain 변환 예시
- [`Repository.md`](Repository.md): Repository와 직접 구현 예시
- [`Query.md`](Query.md): JPQL·JDBC·Aggregate 조회 예시
