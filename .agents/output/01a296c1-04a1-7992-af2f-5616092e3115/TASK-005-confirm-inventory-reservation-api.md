# 재고 예약 확정 API 구현 계획

## 작업 정보

- task_id: TASK-005
- depends_on: [TASK-004]
- branch_name: v1/feat/inventory-api-v1-task-005
- worktree: .worktree/01a296c1-04a1-7992-af2f-5616092e3115/task-005

## 목적

결제 최종 성공으로 확정된 주문의 RESERVED 예약을 재고 차감과 함께 확정한다.

## 작업 범위

- 결제 결과 반영 흐름용 공개 `ConfirmInventoryReservationApi`를 제공한다.
- orderId를 기준으로 해당 주문의 예약을 처리한다. 전용 HTTP 경로는 만들지 않는다.
- 결제 모듈이 최종 성공을 확인한 트랜잭션에서 호출하도록 공개 계약에 선행 조건을 명시한다.

## 참고 문서

- D1: `.agents/infos/domain/inventory/usecase.md` — Inventory 유스케이스별 외부 검증과 상태 전이
- D2: `.agents/infos/domain/inventory/aggregate-root.md` — 재고·예약 수량 불변식
- D3: `.agents/infos/domain/inventory/internal-object.md` — 예약 및 재고 상태 전이
- A1: `.agents/infos/architecture/convention/api/api.md` — 모듈 공개 계약과 DTO 분리
- A2: `.agents/infos/architecture/convention/application/application.md` — 유스케이스와 트랜잭션 경계
- A4: `.agents/infos/architecture/module/spring-modulith.md` — 모듈 공개 영역과 공개 API를 통한 호출
- T1: `.agents/infos/testing/test.md` — TDD와 계층별 검증

## SUB-TASK-001. 예약 확정 불변식

### 참고 문서

D2, D3, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/domain/Inventory.java`
- `src/main/java/com/ecommerce/project/inventory/internal/domain/InventoryReservation.java`
- `src/test/java/com/ecommerce/project/inventory/internal/domain/InventoryTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/domain/InventoryReservationTest.java`

### 자세한 설명

RESERVED → CONFIRMED만 허용하고 확정 수량만 총 재고에서 차감한다. 
다른 최종 상태는 변경하지 않는다.

### Commit

- `feat: 재고 예약 확정 불변식 적용`

## SUB-TASK-002. 주문 예약 조회와 잠금

### 참고 문서

D1, D2, A2, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/persist/InventoryRepository.java`
- `src/test/java/com/ecommerce/project/inventory/internal/persist/InventoryRepositoryTest.java`

### 자세한 설명

주문 ID로 연결된 Inventory와 예약을 조회한다. 
여러 Inventory를 일정한 ID 순서로 잠가 동일 예약의 확정·해제 경합과 재고 변경을 직렬화한다.
실제 데이터베이스에서 조회와 잠금 동작을 검증한다.

### Commit

- `feat: 주문 예약 확정 조회와 잠금 구현`

## SUB-TASK-003. 예약 확정 공개 계약

### 참고 문서

D1, A1, A4

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/api/ConfirmInventoryReservationApi.java`
- `src/main/java/com/ecommerce/project/inventory/api/request/ConfirmInventoryReservationReq.java`
- `src/main/java/com/ecommerce/project/inventory/api/response/ConfirmInventoryReservationRes.java`

### 자세한 설명

결제 모듈이 최종 성공을 확인한 뒤 주문 ID로 호출하는 계약을 정의한다. 
처리된 예약 수와 차감된 총 수량을 결과에 담고 Inventory 내부 Entity는 공개하지 않는다.

### Commit

- `feat: 재고 예약 확정 공개 계약 정의`

## SUB-TASK-004. 예약 확정 공개 API 구현

### 참고 문서

D1, D2, D3, A1, A2, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/application/ConfirmInventoryReservationApiImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/exception/InventoryErrorCode.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/ConfirmInventoryReservationApiImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/ConfirmInventoryReservationApiIntegrationTest.java`

### 자세한 설명

ApiImpl이 주문 ID를 검증하고 하나의 쓰기 트랜잭션 안에서 모든 Inventory 잠금을 획득한 뒤 RESERVED 예약을 확정한다. 
각 Inventory의 총 수량을 확정 수량만큼 차감하고 CLOSING의 마지막 예약이 끝나면 CLOSED로 전환한다. 
예약이 없거나 이미 최종 상태이면 비즈니스 오류를 반환한다. 일부 처리에 실패하면 전체를 롤백하며 공개 응답에는 내부 Entity를 노출하지 않는다.

### Commit

- `feat: 재고 예약 확정 공개 기능 구현`

## 최종 검증 조건

- 성공·중복 확정 거부·복수 Inventory 롤백·마지막 예약 종료 시 CLOSED 전환이 검증된다.
- 확정·해제·예약·수량 변경이 같은 Inventory Root 잠금을 사용하는지 실제 MySQL 동시성 테스트로 확인한다.
- 결제 최종 성공 확인 후에만 호출한다는 선행 조건을 공개 계약에 명시한다. 결제 흐름 구현 시 후속 통합 검증 대상으로 연결한다.
