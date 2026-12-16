---
name: presentation-controller.py-convention
description: HTTP Controller의 명명, 입력 변환과 UseCase 연결 규칙을 정의한다.
---

# Controller

## 1. 명명

- 이름은 `{Resource}Controller` 형식을 사용한다.
- Controller는 `internal/presentation/controller`에 둔다.
- HTTP 요청을 UseCase 실행으로 연결하는 역할만 담당한다.

## 2. 기본 구조

- 경로 변수, 쿼리 파라미터와 Body를 Presentation Request로 받는다.
- Request를 Application Command로 변환한다.
- UseCase Result를 Response로 변환한다.
- HTTP 상태 코드와 외부 응답 형식을 결정한다.
- Domain Entity와 Persist Entity를 직접 반환하지 않는다.

```java
@RestController
@RequiredArgsConstructor
public class ProductController {

    private final CreateProductUseCase createProductUseCase;

    @PostMapping("/products")
    public CreateProductRes create(@Valid @RequestBody CreateProductReq request) {
        CreateProductCommand command = CreateProductCommand.from(request);
        CreateProductResult result = createProductUseCase.execute(command);
        return CreateProductRes.from(result);
    }
}
```

## 관련 문서

- [`presentation.md`](presentation.md)
- [`Request.md`](Request.md)
- [`Response.md`](Response.md)
- [`EntryPoint.md`](EntryPoint.md)
