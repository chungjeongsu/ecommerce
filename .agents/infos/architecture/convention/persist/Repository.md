---
name: persist-repository-convention
description: Repository 인터페이스와 직접 구현체의 구조 규칙을 정의한다.
---

# Repository

## 1. 명명

- 이름은 대상 Persist Entity의 역할을 표현한다.
- Repository 인터페이스와 구현체는 `persist`에 둔다.
- 직접 구현이 필요하면 `{Name}RepositoryCustom`, `{Name}RepositoryImpl`을 사용한다.

## 2. 기본 구조

- 단순 CRUD와 메서드 쿼리로 충분하면 Spring Data Repository를 사용한다.
- 반환 모델은 Persist 모델을 기준으로 한다.
- Application과 Domain에 Spring Data Repository 타입을 노출하지 않는다.
- Repository에 도메인 업무 규칙을 작성하지 않는다.

```java
public interface InventoryRepository
        extends JpaRepository<InventoryEntity, Long> {

    Optional<InventoryEntity> findByVariantId(Long variantId);
}
```

```java
public interface InventoryRepositoryCustom {

    List<InventoryEntity> findReservable(...);
}
```

## 관련 문서

- [`persist.md`](persist.md)
- [`Entity.md`](Entity.md)
- [`Query.md`](Query.md)
