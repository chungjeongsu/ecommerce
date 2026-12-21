# 재고 판매 재개 API 구현 계획

## 작업 정보

- task_id: TASK-008
- depends_on: [TASK-007]
- branch_name: v1/feat/inventory-api-v1-task-008
- worktree: .worktree/01a296c1-04a1-7992-af2f-5616092e3115/task-008

## 목적

종료된 Inventory를 기존 수량과 예약 이력을 유지한 채 다시 ACTIVE로 만든다.

## 작업 범위

- `PATCH /variants/{variantId}/inventory/status`에 sellerId와 `ACTIVE` 요청을 받는다.
- HTTP Controller가 호출하는 내부 `ResumeInventoryUseCase`를 제공한다.
- Product 공개 API에서 Variant가 ACTIVE인지 확인한다.

## 참고 문서

- D1: `.agents/infos/domain/inventory/usecase.md` — Inventory 유스케이스별 외부 검증과 상태 전이
- D2: `.agents/infos/domain/inventory/aggregate-root.md` — 재고·예약 수량 불변식
- D3: `.agents/infos/domain/inventory/internal-object.md` — 예약 및 재고 상태 전이
- A2: `.agents/infos/architecture/convention/application/application.md` — 유스케이스와 트랜잭션 경계
- A3: `.agents/infos/architecture/convention/presentation/presentation.md` — HTTP 입력·출력 변환
- A4: `.agents/infos/architecture/module/spring-modulith.md` — 모듈 공개 영역과 공개 API를 통한 호출
- T1: `.agents/infos/testing/test.md` — TDD와 계층별 검증

## SUB-TASK-001. 재개 불변식

### 참고 문서

D1, D3, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/domain/Inventory.java`
- `src/test/java/com/ecommerce/project/inventory/internal/domain/InventoryTest.java`

### 자세한 설명

CLOSED → ACTIVE만 허용한다. CLOSED는 진행 중인 RESERVED 예약이 없는 상태다. 
CONFIRMED·RELEASED 예약 이력은 재개를 막지 않으며 삭제하거나 변경하지 않는다. 기존 총 수량도 유지한다.

### Commit

- `feat: 재고 재개 불변식 적용`

## SUB-TASK-002. 재고 재개 유스케이스

### 참고 문서

D1, A2, A4, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/application/usecase/ResumeInventoryUseCase.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/ResumeInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/command/ResumeInventoryCommand.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/result/ResumeInventoryResult.java`
- `src/main/java/com/ecommerce/project/inventory/internal/exception/InventoryErrorCode.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/ResumeInventoryUseCaseImplTest.java`

### 자세한 설명

UserApi로 판매자 자격을, Product 공개 API로 소유자와 Variant ACTIVE 상태를 확인한다. 존재하지 않는 Inventory와 유효하지 않은 상태를 구분한다.

### Commit

- `feat: 재고 재개 유스케이스 구현`

## SUB-TASK-003. 재고 재개 HTTP 진입점

### 참고 문서

A3, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/presentation/controller/InventoryController.java`
- `src/main/java/com/ecommerce/project/inventory/internal/presentation/request/ResumeInventoryReq.java`
- `src/main/java/com/ecommerce/project/inventory/internal/presentation/response/ResumeInventoryRes.java`
- `src/test/java/com/ecommerce/project/inventory/ResumeInventoryApiIntegrationTest.java`

### 자세한 설명

Controller가 재개 UseCase를 호출하고 결과를 HTTP 응답으로 변환한다. 판매자 권한과 잘못된 상태의 오류를 검증한다.

### Commit

- `feat: 재고 재개 웹 인터페이스 구현`

## 최종 검증 조건

- 재개 성공·타인 Variant·STOPPED Variant·CLOSING 재개 거부·CONFIRMED/RELEASED 예약 이력 보존이 검증된다.
- 전체 Inventory API 및 기존 Product 연동 회귀 테스트가 통과한다.
