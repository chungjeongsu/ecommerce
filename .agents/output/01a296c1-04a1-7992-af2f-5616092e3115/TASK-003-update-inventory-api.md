# 재고 수량 변경 API 구현 계획

## 작업 정보

- task_id: TASK-003
- depends_on: [TASK-002]
- branch_name: v1/feat/inventory-api-v1-task-003
- worktree: .worktree/01a296c1-04a1-7992-af2f-5616092e3115/task-003

## 목적

판매자가 총 재고를 늘리거나 예약 중 수량 이상으로 조정한다.

## 작업 범위

- `PATCH /variants/{variantId}/inventory/quantity`: sellerId, 새 총 수량.
- HTTP Controller가 호출하는 내부 `UpdateInventoryUseCase`를 제공한다.
- `ACTIVE` 상태에서만 변경하고 기존 예약 수량·상태를 유지한다.

## 참고 문서

- D1: `.agents/infos/domain/inventory/usecase.md` — Inventory 유스케이스별 외부 검증과 상태 전이
- D2: `.agents/infos/domain/inventory/aggregate-root.md` — 재고·예약 수량 불변식
- D3: `.agents/infos/domain/inventory/internal-object.md` — 예약 및 재고 상태 전이
- A2: `.agents/infos/architecture/convention/application/application.md` — 유스케이스와 트랜잭션 경계
- A3: `.agents/infos/architecture/convention/presentation/presentation.md` — HTTP 입력·출력 변환
- A4: `.agents/infos/architecture/module/spring-modulith.md` — 모듈 공개 영역과 공개 API를 통한 호출
- T1: `.agents/infos/testing/test.md` — TDD와 계층별 검증

## SUB-TASK-001. 수량 변경 불변식

### 참고 문서

D1, D2, D3, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/domain/Inventory.java`
- `src/test/java/com/ecommerce/project/inventory/internal/domain/InventoryTest.java`

### 자세한 설명

새 수량은 0 이상이며 RESERVED 합계 이상이어야 한다. 실패 시 원래 수량을 보존한다.

### Commit

- `feat: 재고 수량 변경 불변식 적용`

## SUB-TASK-002. 예약과 수량 변경의 저장소 잠금

### 참고 문서

D1, D2, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/persist/InventoryRepository.java`
- `src/test/java/com/ecommerce/project/inventory/internal/persist/InventoryRepositoryTest.java`

### 자세한 설명

수량 변경과 예약이 같은 Inventory 행을 잠그도록 변경 조회를 제공한다. 
실제 데이터베이스에서 경합 시 예약 수량을 초과한 총 재고 변경을 막는지 검증한다.

### Commit

- `feat: 재고 수량 변경을 위한 저장소 잠금 구현`

## SUB-TASK-003. 재고 수량 변경 유스케이스

### 참고 문서

D1, A2, A4, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/application/usecase/UpdateInventoryUseCase.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/UpdateInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/command/UpdateInventoryCommand.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/result/UpdateInventoryResult.java`
- `src/main/java/com/ecommerce/project/inventory/internal/exception/InventoryErrorCode.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/UpdateInventoryUseCaseImplTest.java`

### 자세한 설명

UserApi로 판매자 자격을, Product 공개 API로 소유권을 확인한다. ACTIVE Inventory만 변경하고 예약 중 수량을 유지한다.

### Commit

- `feat: 재고 수량 변경 유스케이스 구현`

## SUB-TASK-004. 재고 수량 변경 HTTP 진입점

### 참고 문서

A3, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/presentation/controller/InventoryController.java`
- `src/main/java/com/ecommerce/project/inventory/internal/presentation/request/UpdateInventoryReq.java`
- `src/main/java/com/ecommerce/project/inventory/internal/presentation/response/UpdateInventoryRes.java`
- `src/test/java/com/ecommerce/project/inventory/UpdateInventoryApiIntegrationTest.java`

### 자세한 설명

Controller가 UseCase를 호출해 요청한 총 수량으로 변경한다. 수량 경계·권한·마감 상태의 실패 응답을 검증한다.

### Commit

- `feat: 재고 수량 변경 웹 인터페이스 구현`

## 최종 검증 조건

- 증가·감소·예약량 미만·CLOSING/CLOSED·동시 예약 충돌의 결과가 검증된다.
- 재고와 예약 이력이 보존되고 HTTP 통합 테스트가 통과한다.
