---
name: persist-entity-convention
description: JPA Entity의 위치, 매핑과 Domain 변환 규칙을 정의한다.
---

# Persist Entity

## 1. 명명

- 이름은 `{Name}Entity` 형식을 사용한다.
- JPA Entity는 `internal/persist`에 둔다.
- Domain Entity와 Persist Entity를 구분한다.

## 2. 기본 구조

- JPA 매핑은 Persist Entity에 둔다.
- JPA Entity를 Domain 객체나 API Response로 직접 반환하지 않는다.
- `@Entity`, `@Table`, `@Id`와 필요한 연관관계를 명시한다.
- 영속성 모델의 구조가 Domain 불변식과 행위를 대신하지 않도록 한다.

```java
@Entity
@Getter
@Table(name = "inventory")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InventoryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long variantId;
}
```

Domain 객체와 영속성 모델이 다르면 변환 책임은 Persist에 둔다.

## 관련 문서

- [`persist.md`](persist.md)
- [`Repository.md`](Repository.md)
- [`Query.md`](Query.md)
