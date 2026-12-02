---
name: application-api-facade-convention
description: 여러 API 행위와 외부 호출의 실행 순서를 조정하는 Facade 규칙을 정의한다.
---

# API Facade

## 1. 명명

- 이름은 `{ActionName}ApiFacade` 형식을 사용한다.
- `{ActionName}Api`를 구현한다.
- `{ActionName}ApiImpl`의 행위와 필요한 Infra 호출을 조합한다.

## 2. 기본 구조

- 구현체는 모듈의 `internal/application`에 둔다.
- `ApiImpl`의 여러 행위와 `Infra` 외부 호출 순서를 조정한다.
- 별도 트랜잭션 경계나 Spring AOP 프록시 진입점이 필요할 때만 사용한다.
- Facade가 트랜잭션을 소유하면 `ApiImpl`과 중복 선언하지 않는다.
- public API 메서드는 호출 순서가 위에서 아래로 읽히도록 작성한다.

```java
@Service
@RequiredArgsConstructor
public class AApiFacade implements AApi {

    private final AApiImpl apiImpl;
    private final AInfra infra;

    @Override
    public AResponse execute(final ARequest request) {
        AStepResponse step1 = apiImpl.behavior1(request);
        AInfraResponse infraResponse = infra.call(step1);
        return apiImpl.behavior2(step1, infraResponse);
    }
}
```

```text
AFacadeImpl
  ├─ AImpl.행위1()
  ├─ AInfra.call()
  └─ AImpl.행위2()
```

Facade에는 행위 호출 순서, 외부 호출과 단계 사이의 결과 전달만 작성한다. Domain 규칙, Repository 조회·저장, HTTP 변환과 다른 모듈의 `internal` 구현 호출은 작성하지 않는다.

## 관련 문서

- [`application.md`](application.md)
- [`ApiImpl.md`](ApiImpl.md)
- [`UseCaseImpl.md`](UseCaseImpl.md)
- [`UseCaseFacade.md`](UseCaseFacade.md)
