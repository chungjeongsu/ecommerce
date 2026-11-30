---
name: application-usecase-facade-convention
description: UseCase 트랜잭션 경계를 분리할 때 사용하는 Facade의 기본 규칙을 정의한다.
---

# UseCase Facade

## 1. 명명

- 이름은 `{ActionName}UseCaseFacade` 형식을 사용한다.
- `{ActionName}UseCase`를 구현한다.
- `{ActionName}UseCaseImpl`의 행위와 필요한 Infra 호출을 조합한다.

## 2. 기본 구조

- Facade 구현체는 모듈의 `internal/application`에 둔다.
- Facade는 `AImpl`의 여러 행위와 `AInfra`의 외부 호출 순서를 조정한다.
- 별도 트랜잭션 경계나 Spring AOP 프록시 진입점이 필요할 때만 사용한다.
- Facade가 트랜잭션 경계를 소유하면 `AImpl`과 중복 선언하지 않는다.
- Facade에는 행위 호출 순서, 외부 호출과 단계 사이의 결과 전달만 작성한다. 
- 도메인 규칙, Repository 조회·저장, HTTP 변환은 작성하지 않는다.

```java
@Service
@RequiredArgsConstructor
public class AUseCaseFacade implements AUseCase {

    private final AImpl aImpl;
    private final AInfra aInfra;

    @Override
    public AResult execute(final ACommand command) {
        AStepResult step1 = aImpl.behavior1(command);
        AInfraResult infraResult = aInfra.call(step1);
        return aImpl.behavior2(step1, infraResult);
    }
}
```

## 관련 문서

- [`application.md`](application.md)
- [`UseCase.md`](UseCase.md)
- [`UseCaseImpl.md`](UseCaseImpl.md)
- [`ApiImpl.md`](ApiImpl.md)
