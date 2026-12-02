---
name: domain-entity-convention
description: JPA 엔티티 코드 작성 규칙을 정의한다. 
---

# Entity

- 위에 부터 순서에 맞게 구현된다.

## 1. 객체 구조

- 모든 필드는 private으로 선언한다.
- 영속 필드에는 final을 사용하지 않는다.
- JPA 기본 생성자는 protected로 선언한다.
- 메서드의 매개변수에는 final을 사용한다.

### 1-1. 기본 구조

```java
@Entity
@Getter
@Table(name = "product")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "product_id")
    private Long id;

    @Column(name = "name")
    private String name;
    
    @Column(name = "price")
    private int price;

    @Enumerated(EnumType.STRING)
    @Column(name = "product_status")
    private ProductStatus productStatus;

    @Getter(AccessLevel.NONE)
    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Option> options = new ArrayList<>();
}
```

### 1-2. 관계

```java
@Entity
@Getter
@Table(name = "product_option")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Option {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "option_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Long productId;
}
```

## 2. 객체 생성자

- 초기 상태가 정해진 속성은 생성자 내부에서 초기화한다.
- 컬렉션은 필드 선언 시 초기화하니 따로 초기화하지 않는다.
- JPA가 관리하는 식별자는 생성자에서 할당하지 않는다.

```java
private Product(final String name, final int price) {
    this.name = validateName(name);
    this.price = validatePrice(price);
    this.productStatus = ProductStatus.STOPPED;
}
```

## 3. 객체 행위

### 3-1. 행위와 규칙

- 외부에 공개할 행위만 public으로 선언한다.
- 동일한 검증 로직은 private 메서드로 분리한다.
- 행위에 대해 전, 후 규칙이 필요하다면, [5. 규칙 검증]을 참고한다.

```java
public void changeOptionName(final Option option, final String name) {
    ensureOptionBelongsToProduct(option);
    ensureOptionNameNotDuplicated(option, name);
    option.changeName(name);
}
```

### 3-2. 내부 상태 보호

- 모든 객체는 `Setter`를 제공하지 않고, 컬렉션의 직접 변경을 방지한다.

```java
public List<Option> getOptions() {
    return List.copyOf(options);
}
```

## 4. 객체 생성

- 정적 팩토리 메서드를 사용한다.
  - 인자가 여러개일 시 of()
  - 인자가 한개일 시 from()

```java
public static Product from(final String name) {
    return new Product(name);
}
```

## 5. 규칙 검증

- private 접근 제한자로 선언한다.
- 검증 메서드는 객체의 상태를 변경하지 않는다.
- 규칙 위반 시 즉시 예외를 발생시킨다.

### 5-1. 조건 검증 (ensure)

- 객체 최하단 `// 불변식======================================` 주석 아래에 작성한다.
- 행위에 대한 조건을 검증한다.
- 어떤 조건을 충족해야하는지 명확히 네이밍한다.

```java
private void ensureOptionBelongsToProduct(final Option option) {
    if (option == null || !options.contains(option)) {
        throw new IllegalArgumentException("Option은 Product에 속해야 합니다.");
    }
}
```

### 5-2. 속성 불변식 검증 (validate)

- 객체 속성의 불변식을 검증한다.
- 검증된 값을 반환할 수 있으며 생성자에서 사용될 수 있다.

```java
private String validateName(final String name) {
    if (name == null || name.isBlank()) {
        throw new IllegalArgumentException("상품명은 필수입니다.");
    }

    String trimmedName = name.trim();

    if (trimmedName.length() < 3 || trimmedName.length() > 12) {
        throw new IllegalArgumentException("잘못된 상품명 길이입니다.");
    }

    return trimmedName;
}
```
## 관련 문서

- [`domain.md`](domain.md): Domain 객체와 Aggregate 규칙
- [`../persist/Entity.md`](../persist/Entity.md): Persist Entity와 영속성 매핑

