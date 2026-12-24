# 재고 예약 해제 API 구현 계획

## 작업 정보

- task_id: TASK-006
- depends_on: [TASK-005]
- branch_name: v1/feat/inventory-api-v1-task-006
- worktree: .worktree/01a296c1-04a1-7992-af2f-5616092e3115/task-006

## 목적

주문 취소·만료 또는 결제 최종 실패 시 예약을 해제하고 총 재고를 유지한다.

## 작업 범위

- 주문 및 결제 결과 반영 흐름용 공개 `ReleaseInventoryReservationApi`를 제공한다.
- orderId로 모든 RESERVED 예약을 처리한다. 전용 HTTP 경로는 만들지 않는다.
- `IN_PROGRESS` 또는 `UNKNOWN` 결제에서는 호출하지 않는 선행 조건을 계약에 명시한다.

## 참고 문서

- D1: `.agents/infos/domain/inventory/usecase.md` — Inventory 유스케이스별 외부 검증과 상태 전이
- D2: `.agents/infos/domain/inventory/aggregate-root.md` — 재고·예약 수량 불변식
- D3: `.agents/infos/domain/inventory/internal-object.md` — 예약 및 재고 상태 전이
- A1: `.agents/infos/architecture/convention/api/api.md` — 모듈 공개 계약과 DTO 분리
- A2: `.agents/infos/architecture/convention/application/application.md` — 유스케이스와 트랜잭션 경계
- A4: `.agents/infos/architecture/module/spring-modulith.md` — 모듈 공개 영역과 공개 API를 통한 호출
- T1: `.agents/infos/testing/test.md` — TDD와 계층별 검증

## SUB-TASK-001. 예약 해제 불변식

### 참고 문서

D2, D3, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/domain/Inventory.java`
- `src/main/java/com/ecommerce/project/inventory/internal/domain/InventoryReservation.java`
- `src/test/java/com/ecommerce/project/inventory/internal/domain/InventoryTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/domain/InventoryReservationTest.java`

### 자세한 설명

RESERVED → RELEASED만 허용한다. 총 수량은 유지한다. CONFIRMED 예약은 해제할 수 없다.

### Commit

- `feat: 재고 예약 해제 불변식 적용`

## SUB-TASK-002. 예약 해제 공개 계약

### 참고 문서

D1, A1, A4

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/api/ReleaseInventoryReservationApi.java`
- `src/main/java/com/ecommerce/project/inventory/api/request/ReleaseInventoryReservationReq.java`
- `src/main/java/com/ecommerce/project/inventory/api/response/ReleaseInventoryReservationRes.java`

### 자세한 설명

주문·결제 모듈이 주문 ID로 예약 해제를 요청하는 계약을 정의한다. 
주문 취소·만료 또는 결제 최종 실패가 확인된 뒤에만 호출하고 IN_PROGRESS·UNKNOWN 결제 중에는 호출하지 않는 선행 조건을 명시한다. 
내부 Entity는 공개하지 않는다.

### Commit

- `feat: 재고 예약 해제 공개 계약 정의`

## SUB-TASK-003. 재고 예약 해제 공개 API 구현

### 참고 문서

D1, D2, D3, A1, A2, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/application/ReleaseInventoryReservationApiImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/exception/InventoryErrorCode.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/ReleaseInventoryReservationApiImplTest.java`

### 자세한 설명

TASK-005의 주문별 예약 조회와 Inventory Root의 비관적 쓰기 잠금을 재사용한다. 
주문에 속한 Inventory를 ID 오름차순으로 잠근 뒤 모든 RESERVED 예약을 한 트랜잭션에서 해제한다. 
총 수량은 유지하고 CLOSING의 마지막 예약이 끝나면 CLOSED로 전환한다. 예약이 없거나 이미 최종 상태이면 비즈니스 오류를 반환한다.

### Commit

- `feat: 재고 예약 해제 공개 기능 구현`

## SUB-TASK-004. 예약 해제 원자성 검증

### 참고 문서

D1, D2, A2, T1

### 변경 대상

- `src/test/java/com/ecommerce/project/inventory/ReleaseInventoryReservationApiIntegrationTest.java`

### 자세한 설명

실제 데이터베이스에서 여러 Inventory의 예약이 함께 해제되고 일부 실패 시 전체가 롤백되는지 검증한다. 
확정된 예약의 해제 거부, 총 수량 보존, 마지막 예약 종료 시 CLOSED 전환도 확인한다.

### Commit

- `test: 재고 예약 해제 트랜잭션 검증`

## 최종 검증 조건

- 주문 취소·만료·결제 최종 실패 후 호출 계약이 명시되고 총 재고 유지·다중 예약 롤백·자동 CLOSED가 검증된다.
- 결제 IN_PROGRESS·UNKNOWN 중 호출 금지는 주문·결제 흐름 구현 시 통합 검증한다.
