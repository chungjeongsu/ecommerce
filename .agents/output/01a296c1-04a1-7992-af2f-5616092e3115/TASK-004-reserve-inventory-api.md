# 주문 재고 예약 API 구현 계획

## 작업 정보

- task_id: TASK-004
- depends_on: [TASK-002, TASK-003]
- branch_name: v1/feat/inventory-api-v1-task-004
- worktree: .worktree/01a296c1-04a1-7992-af2f-5616092e3115/task-004

## 목적

한 주문의 모든 항목을 원자적으로 예약하고 재고 부족 정보를 호출자에게 돌려준다.

## 작업 범위

- 주문 모듈용 공개 `ReserveInventoryApi`에 orderId와 각 orderItemId, variantId, quantity 목록을 받는다.
- 전용 HTTP 경로는 만들지 않는다. 주문 생성 HTTP가 예약의 외부 진입점이다.
- Product의 기존 `GetOrderableVariantApi`로 판매 상태를 재검증한다.
- 예약 중복의 기준은 주문 ID와 Inventory ID의 조합이다. 주문 항목 ID가 달라도 같은 주문·Inventory는 다시 예약할 수 없다.

## 참고 문서

- D1: `.agents/infos/domain/inventory/usecase.md` — Inventory 유스케이스별 외부 검증과 상태 전이
- D2: `.agents/infos/domain/inventory/aggregate-root.md` — 재고·예약 수량 불변식
- D3: `.agents/infos/domain/inventory/internal-object.md` — 예약 및 재고 상태 전이
- A1: `.agents/infos/architecture/convention/api/api.md` — 모듈 공개 계약과 DTO 분리
- A2: `.agents/infos/architecture/convention/application/application.md` — 유스케이스와 트랜잭션 경계
- A4: `.agents/infos/architecture/module/spring-modulith.md` — 모듈 공개 영역과 공개 API를 통한 호출
- T1: `.agents/infos/testing/test.md` — TDD와 계층별 검증
- F1: `.agents/infos/architecture/tool/flyway.md` — 적용된 마이그레이션은 수정하지 않고 새 버전으로 변경

## SUB-TASK-001. 재고 예약 불변식

### 참고 문서

D2, D3, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/domain/Inventory.java`
- `src/main/java/com/ecommerce/project/inventory/internal/domain/InventoryReservation.java`
- `src/test/java/com/ecommerce/project/inventory/internal/domain/InventoryTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/domain/InventoryReservationTest.java`

### 자세한 설명

ACTIVE Inventory에만 1개 이상의 수량을 예약한다.
예약 시 총 수량은 유지하고 RESERVED 수량만 늘린다. 
가용량 초과를 거부한다. 주문 항목 ID가 달라도 같은 주문·Inventory의 중복 예약을 거부하며 실패 시 상태를 보존한다.

### Commit

- `feat: 재고 예약 불변식 적용`

## SUB-TASK-002. 예약 중복 기준의 DB 제약 변경

### 참고 문서

D1, D2, F1, T1

### 변경 대상

- `src/main/resources/db/migration/V7__unique_inventory_reservation_order.sql`
- `src/test/java/com/ecommerce/project/inventory/internal/persist/InventoryRepositoryTest.java`

### 자세한 설명

기존 V1 마이그레이션은 수정하지 않는다. 새 마이그레이션에서 (inventory_id, order_id, order_item_id) 고유 제약을 (inventory_id, order_id) 고유 제약으로 교체한다. 기존 데이터에 같은 주문·Inventory 조합이 여러 건 있으면 임의로 삭제하거나 합치지 않고 마이그레이션이 실패하게 하여 데이터를 확인하도록 한다. 실제 데이터베이스 테스트로 주문 항목 ID가 달라도 중복 저장이 거부되는지 검증한다.

### Commit

- `feat: 주문별 재고 예약 고유 제약 변경`

## SUB-TASK-003. 예약 대상 저장소 잠금

### 참고 문서

D2, A2, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/persist/InventoryRepository.java`
- `src/test/java/com/ecommerce/project/inventory/internal/persist/InventoryRepositoryTest.java`

### 자세한 설명

주문의 모든 Variant에 연결된 Inventory를 일정한 ID 순서로 잠가 조회한다. 
실제 데이터베이스에서 두 주문이 같은 재고를 동시에 예약해도 예약 총량이 재고를 넘지 않는지 확인한다.

### Commit

- `feat: 재고 예약 저장소 잠금 구현`

## SUB-TASK-004. 주문용 재고 예약 공개 계약

### 참고 문서

D1, A1, A4

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/api/ReserveInventoryApi.java`
- `src/main/java/com/ecommerce/project/inventory/api/request/ReserveInventoryReq.java`
- `src/main/java/com/ecommerce/project/inventory/api/response/ReserveInventoryRes.java`

### 자세한 설명

주문 ID와 주문 항목별 ID·Variant ID·요청 수량을 입력으로 받는다. 
성공과 재고 부족 결과를 구분하고 부족한 각 Variant의 ID·요청량·가용량을 응답에 포함한다. 
내부 Entity를 공개하지 않는다.

### Commit

- `feat: 주문용 재고 예약 공개 계약 정의`

## SUB-TASK-005. 재고 예약 유스케이스 계약

### 참고 문서

D1, A2

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/application/usecase/ReserveInventoryUseCase.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/command/ReserveInventoryCommand.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/result/ReserveInventoryResult.java`

### 자세한 설명

공개 계약과 분리된 내부 Command·Result를 정의한다. 
재고 부족 Result는 모든 부족 항목을 전달하고, 중복 예약은 실패 Result와 구별되는 비즈니스 예외로 처리한다.

### Commit

- `feat: 재고 예약 유스케이스 계약 정의`

## SUB-TASK-006. 주문 단위 재고 예약 유스케이스

### 참고 문서

D1, D2, A2, A4, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/application/ReserveInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/exception/InventoryErrorCode.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/ReserveInventoryUseCaseImplTest.java`

### 자세한 설명

Product의 GetOrderableVariantApi로 판매 가능 상태를 확인한다. 
모든 Inventory를 잠근 뒤 각 항목의 부족 수량을 수집한다. 
부족 항목이 있으면 예약을 저장하지 않고 실패 Result를 반환한다. 
전부 가능할 때만 한 트랜잭션에서 예약한다. 
중복 예약이나 저장 실패 시 전체를 롤백한다.

### Commit

- `feat: 주문 단위 재고 예약 유스케이스 구현`

## SUB-TASK-007. 재고 예약 공개 API 구현

### 참고 문서

A1, A2, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/application/ReserveInventoryApiImpl.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/ReserveInventoryApiImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/ReserveInventoryApiIntegrationTest.java`

### 자세한 설명

공개 요청을 내부 Command로 변환하고 성공·재고 부족 Result를 공개 응답으로 변환한다. 
주문 모듈이 내부 패키지를 참조하지 않고 계약을 사용할 수 있는지 검증한다.

### Commit

- `feat: 주문 단위 재고 예약 공개 기능 구현`

## 최종 검증 조건

- 복수 항목 성공·하나 실패 시 전체 롤백·같은 주문·Inventory 중복·품절·판매 중지·경합 초과 예약 방지가 통과한다.
- V7 마이그레이션이 빈 DB에서 적용되고 중복 조합이 있는 기존 데이터에는 무손실로 실패한다.
- 주문 모듈은 공개 API만 참조할 수 있다.
