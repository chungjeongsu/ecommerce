---
name: application-usecase-implementation-convention
description: UseCase의 개별 Application 행위 구현 규칙을 정의한다.
---

# UseCaseImpl

## 1. 명명

- 이름은 `{ActionName}UseCaseImpl` 형식을 사용한다.
- `{ActionName}UseCase`를 구현한다.
- 하나의 Application 행위를 구현한다.

## 2. 기본 구조

- 구현체는 모듈의 `internal/application`에 둔다.
- `@Service`와 생성자 주입을 사용한다.
- Command 입력 형식은 Bean Validation으로 검증하고, 외부 조건을 확인한 뒤 Domain·Persist·Infra·API를 조합한다.
- Domain 행위 호출 결과를 Result로 변환한다.
- Facade가 여러 행위를 조합할 경우, 각 행위는 UseCaseImpl의 의미 있는 메서드로 제공한다.
- UseCaseImpl이 트랜잭션을 소유하면 Facade에 같은 트랜잭션을 중복 선언하지 않는다.

```java
@Service
@RequiredArgsConstructor
public class CreateProductUseCaseImpl implements CreateProductUseCase {

    private final ProductRepository productRepository;
    private final UserApi userApi;

    @Override
    @Transactional
    public CreateProductResult execute(@NotNull @Valid final CreateProductCommand command) {
        
        AuthorizeSellerRes authorization = userApi.authorizeSeller(new AuthorizeSellerReq(command.sellerId())); //User API 호출
        
        ensureAuthorized(authorization); //판매자 권한 검증
        
        Product product = Product.of(command.sellerId(), command.name(), command.description()); //상품 생성
        
        Product savedProduct = productRepository.save(product); //상품 저장
        
        return toResult(savedProduct);  //반환
    }
}
```

## 3. execute 작성 규칙 - 유스케이스 실행 순서가 자연스럽게 읽히도록 한다!
- `execute()`는 유스케이스의 실행 순서가 위에서 아래로 읽혀야 한다.
- 한 줄에 하나의 의미 있는 Application 행위만 작성한다.
- 메서드 이름은 문장처럼 읽히는 동사형으로 작성한다.
- 변수명은 도메인 개념을 사용한다.
- 세부 검증·조회·변환은 의미가 드러나는 메서드로 위임한다.
- `execute()`에 SQL, DTO 변환, 예외 세부 구현을 직접 작성하지 않는다.
- 중첩 `if`, 반복문, 긴 Stream 표현식은 private 메서드로 분리한다.
- `execute()`의 주요 흐름은 조회, 외부 조건 확인, Domain 행위, 저장, 결과 변환 순서로 표현한다.
- 주석을 통해 유즈케이스 흐름을 더 쉽게 읽히도록 한다.
- [public 메서드 -> public 메서드 호출 순 private 메서드] 순으로 메서드 순서를 둔다.

```java
@Override
@Transactional
public UpdateProductResult execute(final UpdateProductCommand command) {
    Product product = findProduct(command.productId()); //상품 찾기

    ensureSellerOwnsProduct(product, command.sellerId()); //해당 상품 해당 판매자의 상품인지 검증

    ensureProductNameNotDuplicated(product, command.name()); //해당 상품 이름 다른 상품과 중복 검증

    product.changeInformation(command.name(), command.description()); //상품 정보 변경

    Product savedProduct = productRepository.save(product); //상품 저장

    return toResult(savedProduct); //반환
}
```

## 관련 문서

- [`application.md`](application.md)
- [`Command.md`](Command.md)
- [`Result.md`](Result.md)
- [`UseCase.md`](UseCase.md)
- [`UseCaseFacade.md`](UseCaseFacade.md)
- [`ApiImpl.md`](ApiImpl.md)
- [`domain.md`](../domain/domain.md)
- [`persist.md`](../persist/persist.md)
- [`api.md`](../api/api.md)
