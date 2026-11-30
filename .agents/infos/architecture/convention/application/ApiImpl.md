---
name: application-api-implementation-convention
description: 공개 API의 Application 행위, 트랜잭션과 외부 호출을 구현하는 규칙을 정의한다.
---

# ApiImpl

## 1. 명명

- 구현체 이름은 `{ActionName}ApiImpl` 형식을 사용한다.
- `{ActionName}Api`를 구현한다.
- `ApiImpl`은 `Request → Response`, `UseCaseImpl`은 `Command → Result`를 사용한다.

## 2. 기본 구조

- 구현체는 모듈의 `internal/application`에 둔다.
- public API 메서드는 유스케이스 실행 순서가 위에서 아래로 읽히도록 작성한다.
- Facade가 여러 행위를 조합할 경우, `ApiImpl`은 개별 행위를 의미 있는 메서드로 제공한다.
- 트랜잭션을 소유하면 Facade와 중복 선언하지 않는다.

```java
@Service
@RequiredArgsConstructor
public class InventoryApiImpl implements InventoryApi {

    private final InventoryRepository inventoryRepository;
    private final ProductApi productApi;

    @Override
    @Transactional
    public ReservationRes reserve(@NotNull @Valid final ReserveReq request) {
        ReserveInventoryCommand command = toCommand(request);
        ensureReservable(command);

        Inventory inventory = findInventory(command.variantId());
        Reservation reservation = inventory.reserve(command.orderId(), command.quantity());
        inventoryRepository.save(inventory);

        return toResponse(reservation);
    }
}
```

위 예시처럼 public 메서드에는 API 행위의 주요 단계만 드러내고, 세부 검증·조회·변환은 의미 있는 메서드로 위임한다. Domain 불변식과 HTTP Controller 처리는 ApiImpl에 작성하지 않는다.

## 관련 문서

- [`application.md`](application.md)
- [`Command.md`](Command.md)
- [`Result.md`](Result.md)
- [`UseCase.md`](UseCase.md)
- [`UseCaseImpl.md`](UseCaseImpl.md)
- [`UseCaseFacade.md`](UseCaseFacade.md)
- [`ApiFacade.md`](ApiFacade.md)
