# 재고 마감 API 구현 계획

## 작업 정보

- task_id: TASK-007
- depends_on: [TASK-006]
- branch_name: v1/feat/inventory-api-v1-task-007
- worktree: .worktree/01a296c1-04a1-7992-af2f-5616092e3115/task-007

## 목적

판매자가 재고 운영을 종료할 때 기존 Inventory를 삭제하지 않고 신규 예약을 막으며 기존 예약의 종료를 기다린다.

## 작업 범위

- `PATCH /variants/{variantId}/inventory/status`에 sellerId와 `CLOSING` 요청을 받는다.
- 기존 `StartClosingInventoryApi`는 Product Variant 중지 연동에 유지한다.
- `CLOSING`에 RESERVED가 없으면 같은 트랜잭션에서 `CLOSED`로 마감한다.

## 참고 문서

- D1: `.agents/infos/domain/inventory/usecase.md` — Inventory 유스케이스별 외부 검증과 상태 전이
- D2: `.agents/infos/domain/inventory/aggregate-root.md` — 재고·예약 수량 불변식
- D3: `.agents/infos/domain/inventory/internal-object.md` — 예약 및 재고 상태 전이
- A2: `.agents/infos/architecture/convention/application/application.md` — 유스케이스와 트랜잭션 경계
- A3: `.agents/infos/architecture/convention/presentation/presentation.md` — HTTP 입력·출력 변환
- A4: `.agents/infos/architecture/module/spring-modulith.md` — 모듈 공개 영역과 공개 API를 통한 호출
- T1: `.agents/infos/testing/test.md` — TDD와 계층별 검증

## SUB-TASK-001. 마감 상태 전이

### 참고 문서

D1, D2, D3, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/domain/Inventory.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/StartClosingInventoryApiImpl.java`
- `src/test/java/com/ecommerce/project/inventory/internal/domain/InventoryTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/StartClosingInventoryApiImplTest.java`

### 자세한 설명

ACTIVE → CLOSING → CLOSED 순서를 지킨다. 기존 예약은 확정·해제가 가능하고 새 예약과 수량 변경은 막는다.

### Commit

- `feat: 재고 마감 상태 전이 구현`

## SUB-TASK-002. 판매자 재고 마감 유스케이스

### 참고 문서

D1, A2, A4, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/application/usecase/CloseInventoryUseCase.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/CloseInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/command/CloseInventoryCommand.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/result/CloseInventoryResult.java`
- `src/main/java/com/ecommerce/project/inventory/internal/exception/InventoryErrorCode.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/CloseInventoryUseCaseImplTest.java`

### 자세한 설명

UserApi와 Product 공개 API로 판매자 권한·소유권을 확인한다. 기존 Product 중지 연동과 같은 Inventory 상태 전이를 사용한다.

### Commit

- `feat: 판매자 재고 마감 유스케이스 구현`

## SUB-TASK-003. 재고 마감 HTTP 진입점

### 참고 문서

A3, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/presentation/controller/InventoryController.java`
- `src/main/java/com/ecommerce/project/inventory/internal/presentation/request/CloseInventoryReq.java`
- `src/main/java/com/ecommerce/project/inventory/internal/presentation/response/CloseInventoryRes.java`
- `src/test/java/com/ecommerce/project/inventory/CloseInventoryApiIntegrationTest.java`

### 자세한 설명

Controller가 판매자용 UseCase를 호출하고 마감 결과를 HTTP 응답으로 변환한다. 예약 없음·예약 남음과 권한 오류를 검증한다.

### Commit

- `feat: 재고 마감 웹 인터페이스 구현`

## 최종 검증 조건

- 예약 없음·예약 남음·마지막 확정/해제·권한 실패·기존 Variant 중지 경로가 검증된다.
- 물리 삭제는 수행하지 않는다.
