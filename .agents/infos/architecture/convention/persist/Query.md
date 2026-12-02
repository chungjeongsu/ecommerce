---
name: persist-query-convention
description: JPQL, JDBC와 Aggregate 조회 전략의 기본 규칙을 정의한다.
---

# Persist Query

## 1. 기본 구조

- 메서드 이름으로 표현하기 어려운 조회는 JPQL 또는 직접 구현 Query를 사용한다.
- JPQL에 영속성 외 계층의 업무 규칙을 넣지 않는다.
- 대량 조회·변경이나 복잡한 SQL이 필요하면 JDBC를 사용할 수 있다.
- JDBC 사용 여부를 Application과 Domain에 노출하지 않는다.

```java
@Query("""
    select inventory
    from InventoryEntity inventory
    where inventory.variantId = :variantId
    """)
Optional<InventoryEntity> findByVariantId(@Param("variantId") Long variantId);
```

## 2. Aggregate 조회

- Aggregate 변경 조회는 Root를 기준으로 수행한다.
- 필요한 내부 객체는 Root와 함께 로딩한다.
- 필요한 경우 `fetch join`으로 N+1을 방지한다.
- Aggregate 경계를 넘어 다른 Aggregate를 한 번에 조회하거나 변경하지 않는다.
- 여러 컬렉션을 무분별하게 조인하지 않는다.

```java
@Query("""
    select distinct product
    from ProductEntity product
    join fetch product.options options
    join fetch options.values
    where product.id = :productId
    """)
Optional<ProductEntity> findForChange(@Param("productId") Long productId);
```

## 관련 문서

- [`persist.md`](persist.md)
- [`Entity.md`](Entity.md)
- [`Repository.md`](Repository.md)
