# 재고 배정 수량과 총량 정정 구현 계획

## 작업 정보

- task_id: TASK-001
- depends_on: []
- branch_name: v1/feat/refactor-new-domain-rule-task-001
- worktree: .worktree/01a2c209-6244-74b0-bef6-86003a938575/task-001

## 목적

판매자가 총 재고를 정정하고 결제 시스템이 예약을 확정할 때, 확정 수량도 계속 배정된 수량으로 보존한다. 
총량 10에서 3개 예약 후 확정해도 총량 10·가용 7을 유지한다.

## 작업 범위

Inventory 계산과 수량 정정 API, 예약 확정·해제 회귀 테스트를 다룬다.
사용자가 기존 재고 데이터가 없음을 확인했으므로 총량 데이터 변환과 이를 위한 마이그레이션은 작성하지 않는다.
재고 등록 기본 상태는 TASK-003에서 변경한다.

## 참고 문서

- 문서 Key의 경로: [참고 문서](notes/references.md)
- 선행 필독: [변경 분석과 공통 구현 규칙](notes/change-analysis.md)
- 이 Task의 근거: I1, I2, I3, A3, A4, A8, T1

## SUB-TASK-001. 배정 수량 계산과 상태별 정정

### 참고 문서

I1, I2, A3, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/domain/Inventory.java`
- `src/test/java/com/ecommerce/project/inventory/internal/domain/InventoryTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/domain/InventoryReservationTest.java`

### 자세한 설명

#### 1. 재고 수량 계산

주문에 확보해 둔 수량은 결제가 확정된 뒤에도 다른 주문에 사용할 수 없다. 이를 배정 수량으로 계산한다.

| 구분 | 계산 방법 |
|---|---|
| 예약 중 수량 | `RESERVED` 예약의 수량 합 |
| 배정 수량 | `RESERVED`와 `CONFIRMED` 예약의 수량 합 |
| 가용 수량 | 총 재고 − 배정 수량 |

`getReservedQuantity()`는 예약 중 수량의 의미를 유지하고, `getAllocatedQuantity()`를 추가한다. `getAvailableQuantity()`는 배정 수량을 기준으로 계산한다. `RELEASED` 예약은 두 합산에서 모두 제외한다.

#### 2. 예약 확정·해제

결제 시스템이 예약 확정을 요청하거나 주문 종료 흐름이 예약 해제를 요청하면 다음과 같이 처리한다.

| 요청 | 예약 상태 변경 | 총 재고 | 배정 수량 | 가용 수량 |
|---|---|---|---|---|
| 확정 | `RESERVED → CONFIRMED` | 유지 | 유지 | 유지 |
| 해제 | `RESERVED → RELEASED` | 유지 | 해제 수량만큼 감소 | 해제 수량만큼 증가 |

`confirmReservation()`에서 총 재고를 차감하는 코드를 제거한다. 해제 시에도 예약 객체를 삭제하지 않고 `RELEASED` 상태로 남겨 이력을 보존한다. 이미 종료된 `CONFIRMED`·`RELEASED` 예약을 다시 변경하는 것은 허용하지 않는다.

예를 들어 총량 10에서 3개를 예약하면 가용은 7이다. 이 예약을 확정하면 총량 10·가용 7을 유지하고, 확정 대신 해제하면 총량 10·가용 10이 된다.

#### 3. 재고 상태별 허용 동작

| 재고 상태 | 신규 예약 | 기존 `RESERVED` 확정·해제 | 총 재고 정정 |
|---|---|---|---|
| `ACTIVE` | 가용 수량 내에서 허용 | 허용 | 배정 수량 이상으로 허용 |
| `CLOSING` | 거부 | 허용 | 거부 |
| `CLOSED` | 거부 | 거부 — 남은 `RESERVED` 예약이 없어야 함 | 배정 수량 이상으로 허용 |

`CLOSING`은 판매 중지 후 기존 예약 처리가 끝나기를 기다리는 상태다. 마지막 `RESERVED` 예약이 확정 또는 해제되면 `CLOSED`로 전환한다. 총 재고나 확정 수량이 남아 있어도 전환하며 예약 이력은 보존한다. `ACTIVE`는 예약 처리가 모두 끝나도 `ACTIVE`를 유지한다.

`CLOSED`는 판매 시작 전이거나 판매 중지 후 모든 예약 처리가 종료된 상태다. 이 상태에서 확정·해제를 요청하면 상태와 수량을 변경하지 않고 거부한다.

판매자가 총 재고를 정정할 때는 `changeTotalQuantity()`가 위 상태 조건과 새 총량 ≥ 배정 수량을 검증한다. 정정 후 판매 상태는 유지한다.

#### 4. 검증 시나리오

- 확정 전후 총량·배정·가용 수량이 유지되는지 확인한다.
- 해제 후 예약 이력은 `RELEASED`로 남고, 총량은 유지되며 가용 수량만 증가하는지 확인한다.
- 새 총량이 배정 수량과 같으면 정정을 허용하고, 작으면 거부한다.
- `CLOSING`에서 마지막 예약 처리 후 `CONFIRMED` 이력만 남아도 `CLOSED`로 전환하는지 확인한다.
- `CLOSED`에서 수량 정정 후 상태가 유지되고, 재개 후에도 가용 수량이 올바른지 확인한다.
- 허용하지 않는 상태 변경·예약 재처리·수량 정정은 실패하고 기존 상태와 수량이 보존되는지 확인한다.

### Commit

- `feat: 확정 수량을 보존하는 재고 배정 규칙 구현`

## SUB-TASK-002. 수량 정정 유스케이스 반영

### 참고 문서

I3, A4, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/application/UpdateInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/exception/InventoryErrorCode.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/UpdateInventoryUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/UpdateInventoryApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/inventory/ConfirmInventoryReservationApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/inventory/ReleaseInventoryReservationApiIntegrationTest.java`

### 자세한 설명

#### 1. 수량 정정 요청 처리

판매자가 총 재고 변경을 요청하면 다음 순서로 처리한다.

1. 기존 판매자 권한·소유권 검증을 수행한다.
2. Inventory 루트를 잠가 동시 수량 변경을 직렬화한다.
3. `changeTotalQuantity()`로 상태·배정 수량 조건을 검증하고 총량을 변경한다.
4. 변경한 총량과 기존 판매 상태를 응답한다.

Application의 `ACTIVE` 전용 검사와 `RESERVED` 수량만 기준으로 하는 검사를 수정한다.
수량 변경 가능 여부의 최종 검증은 Inventory Root가 담당하고, API 오류는 기존 비즈니스 예외 방식으로 반환한다.

#### 2. API 검증

- `ACTIVE`·`CLOSED`에서 정정이 성공하고 응답의 판매 상태는 유지되는지 확인한다.
- `CLOSING` 또는 배정 수량보다 작은 총량 요청은 거부하고 변경을 롤백하는지 확인한다.
- 확정 API는 총량·가용 수량 유지, 해제 API는 총량 유지·가용 수량 증가를 검증하도록 기존 기대값을 수정한다.

### Commit

- `feat: 활성 및 종료 재고의 배정 수량 기준 정정 지원`

## 최종 검증 조건

- [ ] 총량 10·예약 3의 확정 전후 총량 10·가용 7이 유지된다.
- [ ] ACTIVE/CLOSED 정정과 CLOSING 거절, 배정 미만 정정 거절을 검증한다.
- [ ] Inventory 단위·Application·저장소/API 통합 테스트와 bootJar가 통과한다.

