# 재고 생성 API 구현 계획

## 작업 정보

- task_id: TASK-002
- depends_on: [TASK-001]
- branch_name: v1/feat/inventory-api-v1-task-002
- worktree: .worktree/01a296c1-04a1-7992-af2f-5616092e3115/task-002

## 목적

판매자는 Variant별 Inventory를 최초 한 번만 등록한다. 이미 등록된 Variant의 생성 요청은 중복 오류로 거부하고 기존 Inventory의 ID와 이력을 유지한다.

## 작업 범위

- `POST /variants/{variantId}/inventory`: sellerId, 초기 수량.
- HTTP Controller가 호출하는 내부 `CreateInventoryUseCase`를 제공한다.
- STOPPED Variant는 `CLOSED`로 생성하고 ACTIVE Variant는 `ACTIVE`로 생성한다. 이미 존재하면 새로 생성하지 않고 중복 오류를 반환한다.
- 생성 이후 수량은 TASK-003에서, 마감·재개 상태는 TASK-007·008에서 변경한다.

## 참고 문서

- D1: `.agents/infos/domain/inventory/usecase.md` — Inventory 유스케이스별 외부 검증과 상태 전이
- D2: `.agents/infos/domain/inventory/aggregate-root.md` — 재고·예약 수량 불변식
- D3: `.agents/infos/domain/inventory/internal-object.md` — 예약 및 재고 상태 전이
- A2: `.agents/infos/architecture/convention/application/application.md` — 유스케이스와 트랜잭션 경계
- A3: `.agents/infos/architecture/convention/presentation/presentation.md` — HTTP 입력·출력 변환
- A4: `.agents/infos/architecture/module/spring-modulith.md` — 모듈 공개 영역과 공개 API를 통한 호출
- T1: `.agents/infos/testing/test.md` — TDD와 계층별 검증

## SUB-TASK-001. 생성 상태와 수량 불변식

### 참고 문서

D1, D2, D3, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/domain/Inventory.java`
- `src/test/java/com/ecommerce/project/inventory/internal/domain/InventoryTest.java`

### 자세한 설명

초기 수량은 0 이상으로 제한한다. ACTIVE Variant의 Inventory는 ACTIVE로, STOPPED Variant의 Inventory는 CLOSED로 생성할 수 있게 한다. 두 생성 상태와 잘못된 수량을 도메인 테스트로 검증한다.

### Commit

- `feat: 재고 생성 상태와 수량 불변식 적용`

## SUB-TASK-002. Variant별 재고 중복 저장 검증

### 참고 문서

D1, D2, T1

### 변경 대상

- `src/test/java/com/ecommerce/project/inventory/internal/persist/InventoryRepositoryTest.java`

### 자세한 설명

기존 InventoryRepository의 Variant ID 조회와 V1 마이그레이션의 variant_id 고유 제약을 실제 데이터베이스로 검증한다. 동시 생성 시 동일 Variant의 행이 두 개 생기지 않아야 한다.

### Commit

- `test: Variant별 재고 중복 저장 검증`

## SUB-TASK-003. 재고 생성 유스케이스 계약

### 참고 문서

D1, A2

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/application/usecase/CreateInventoryUseCase.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/command/CreateInventoryCommand.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/result/CreateInventoryResult.java`

### 자세한 설명

판매자 ID, Variant ID, 초기 수량을 입력으로 받고 새로 생성된 재고 ID, 총 수량과 상태를 돌려주는 내부 계약을 정의한다.

### Commit

- `feat: 재고 생성 유스케이스 계약 정의`

## SUB-TASK-004. 재고 생성 유스케이스 구현

### 참고 문서

D1, D2, A2, A4, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/application/CreateInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/exception/InventoryErrorCode.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/CreateInventoryUseCaseImplTest.java`

### 자세한 설명

UserApi로 판매자 자격을, Product 공개 API로 Variant 존재·소유권·상태를 확인한다.
기존 Inventory가 있으면 도메인 규칙 INV-UC-004에 따라 중복 생성 예외를 반환한다.
신규 생성 경합의 고유 제약 위반도 동일한 중복 생성 오류로 처리한다.

### Commit

- `feat: 재고 생성 유스케이스 구현`

## SUB-TASK-005. 재고 생성 HTTP 진입점

### 참고 문서

A3, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/presentation/controller/InventoryController.java`
- `src/main/java/com/ecommerce/project/inventory/internal/presentation/request/CreateInventoryReq.java`
- `src/main/java/com/ecommerce/project/inventory/internal/presentation/response/CreateInventoryRes.java`
- `src/test/java/com/ecommerce/project/inventory/CreateInventoryApiIntegrationTest.java`

### 자세한 설명

POST /variants/{variantId}/inventory의 경로 변수와 요청 본문을 검증한다.
Controller가 UseCase를 호출해 생성 결과를 HTTP 응답으로 변환한다. 중복 생성은 충돌 응답으로 변환한다.
권한·소유자·Variant 오류를 매핑한다.

### Commit

- `feat: 재고 생성 웹 인터페이스 구현`

## 최종 검증 조건

- 신규 생성·기존 Inventory 중복 오류·STOPPED 시작 상태·무권한·타인 Variant·중복 경합을 검증한다.
- 기존 Flyway 고유 제약 검증 및 HTTP 통합 테스트가 통과한다.
