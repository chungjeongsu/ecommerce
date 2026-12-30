# 재고 판매 중지·재개와 신규 예약 구현 계획

## 작업 정보

- task_id: TASK-004
- depends_on: [TASK-003]
- branch_name: v1/feat/refactor-new-domain-rule-task-004
- worktree: .worktree/01a2c209-6244-74b0-bef6-86003a938575/task-004

## 목적

판매자는 재고 수량이 남아 있어도 판매를 중지할 수 있다. 중지 이후 신규 주문은 거절하고 기존 예약은 확정·해제한다. 재개는 같은 Inventory와 이력을 사용한다.

## 작업 범위

판매 중지·재개 API와 예약 흐름, Inventory 루트 잠금 구현을 정비한다. Product 상태를 판매 상태로 판정하는 호출을 제거한다.

## 참고 문서

- 문서 Key의 경로: [참고 문서](notes/references.md)
- 선행 필독: [변경 분석과 공통 구현 규칙](notes/change-analysis.md)
- 이 Task의 근거: I1, I2, I3, P3, A6, A8, T1

## SUB-TASK-001. Inventory 루트 잠금 저장소 정비

### 참고 문서

I3, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/persist/InventoryLockRepository.java`
- `src/main/java/com/ecommerce/project/inventory/internal/persist/InventoryLockRepositoryImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/persist/InventoryRepository.java`
- `src/test/java/com/ecommerce/project/inventory/internal/persist/InventoryRepositoryTest.java`

### 자세한 설명

#### 1. 공통 잠금 방식

재고를 변경하는 Application이 대상 Inventory들의 루트 ID를 먼저 결정한 뒤 잠글 수 있도록 Repository를 정비한다.

1. 대상 루트 ID의 중복을 제거한다.
2. 루트 ID 오름차순으로 행을 하나씩 잠근다.
3. 루트를 잠근 뒤 예약 컬렉션을 읽고 상태·수량을 다시 확인한다.

현재의 조인 `FOR UPDATE`와 `ORDER BY`만으로 실제 잠금 순서가 보장된다고 판단하지 않는다. 주문 ID 또는 Variant ID 목록으로 시작하는 조회도 같은 루트 잠금 방식으로 연결한다.

#### 2. 적용과 검증

판매 제어·배치 마감·신규 예약이 이 공통 저장소 기능을 사용하도록 후속 Sub-Task에서 연결한다. 기존 확정·해제 조회도 같은 잠금 방식을 사용하게 한다. MySQL에서 루트 잠금·예약 로딩·복수 ID 정렬과 기존 저장소 조회 결과를 검증한다.

### Commit

- `refactor: Inventory 루트 순차 잠금과 예약 조회 정비`

## SUB-TASK-002. 판매자의 판매 중지 유스케이스 정비

### 참고 문서

I1, I2, I3, A4, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/application/CloseInventoryUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/CloseInventoryUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/CloseInventoryApiIntegrationTest.java`

### 자세한 설명

#### 1. 요청 목적과 처리

판매자가 상품을 삭제하지 않고 신규 주문 접수만 중지하는 기존 기능을 정비한다. 판매자 ID와 Variant ID를 받아 활성 판매자·소유권을 검증한 뒤 Inventory 루트를 잠그고 현재 상태를 확인한다.

| 현재 상태 | 중지 요청 결과 |
|---|---|
| ACTIVE, RESERVED 예약 있음 | CLOSING으로 변경하고 기존 예약 유지 |
| ACTIVE, RESERVED 예약 없음 | CLOSED로 변경 |
| CLOSING 또는 CLOSED | 기존 수동 중지 계약에 따라 상태 오류 반환 |

Product·Variant의 삭제 상태, 총 재고와 예약 이력을 변경하지 않는다. 이미 중지된 재고를 정상 처리하는 상품 삭제용 API와는 요청 목적·오류 처리가 다르다.

#### 2. 검증

활성 판매자·소유권·재고 미존재·허용되지 않는 상태를 검증한다. 재고 수량이 남아 있어도 중지할 수 있고 기존 예약은 취소되지 않는지 단위/API 테스트로 확인한다.

### Commit

- `refactor: 판매자 요청에 따른 재고 판매 중지 정비`

## SUB-TASK-003. 판매자의 판매 재개 유스케이스 정비

### 참고 문서

I3, P3, A4, A6, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/application/ResumeInventoryUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/ResumeInventoryUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/ResumeInventoryApiIntegrationTest.java`

### 자세한 설명

#### 1. 요청 조건과 잠금 순서

판매자가 중지한 재고의 판매를 다시 시작하는 기존 기능을 정비한다. 최초 판매 시작도 이 유스케이스를 사용한다.

1. 활성 판매자 권한을 확인한다.
2. 공개 Product 잠금 API로 소유 Product 루트를 잠그고 소유권·Product와 Variant의 미삭제 여부를 확인한다.
3. Inventory 루트를 잠근 뒤 CLOSED 상태인지 다시 확인한다.
4. 기존 Inventory를 ACTIVE로 변경하고 결과를 반환한다.

Product → Inventory 순서를 지키고 같은 트랜잭션에서 검증·변경한다. 삭제 대상이면 재개를 거절하며 Product·Variant를 자동 복구하지 않는다.

#### 2. 보존과 검증

새 Inventory를 만들지 않고 기존 식별자·수량·예약 이력을 보존한다. 권한·소유권·삭제 상태·재고 미존재·CLOSED가 아닌 상태의 거절을 검증한다. CLOSED → ACTIVE 전환 후에도 기존 가용 수량 계산이 유지되는지 확인한다.

### Commit

- `refactor: 상품 삭제 여부 검증과 기존 재고 판매 재개 정비`

## SUB-TASK-004. 상품 삭제용 재고 배치 마감 API 정비

### 참고 문서

I3, P3, A6, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/api/StartClosingInventoryApi.java`
- `src/main/java/com/ecommerce/project/inventory/api/request/StartClosingInventoryReq.java`
- `src/main/java/com/ecommerce/project/inventory/api/response/StartClosingInventoryRes.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/StartClosingInventoryApiImpl.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/StartClosingInventoryApiImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/StartClosingInventoryApiIntegrationTest.java`

### 자세한 설명

#### 1. 호출자와 목적

Product 모듈이 상품·Variant를 삭제하기 전에 연결된 재고의 신규 판매 접수를 중지하도록 요청하는 모듈 간 API다. 판매자가 직접 호출하는 CloseInventoryUseCase와 분리한다. 활성 판매자·소유권 검증은 삭제 흐름을 소유한 Product Application이 수행한다.

Product 전체 삭제를 위해 Variant ID 목록을 받는 배치 입력을 추가한다. 단일 Variant 삭제도 같은 마감 로직을 사용하며, 기존 단일 입력 소비자는 호환되게 유지하거나 같은 커밋에서 갱신한다.

| 연결 재고 상태 | 삭제용 마감 결과 |
|---|---|
| 재고 없음 | 마감할 대상 없이 정상 처리 |
| ACTIVE, RESERVED 예약 있음 | CLOSING으로 전환하고 정상 처리 |
| ACTIVE, RESERVED 예약 없음 | CLOSED로 전환하고 정상 처리 |
| CLOSING 또는 CLOSED | 현재 상태를 유지하고 정상 처리 |

#### 2. 원자성과 검증

모든 Inventory ID를 수집·중복 제거·정렬해 루트를 잠근 뒤 마감한다. Variant 순서로 단일 API를 반복 호출해 Inventory 잠금 순서가 섞이지 않도록 한다. Product를 먼저 잠근 호출자의 트랜잭션에 참여하고 실제 마감 실패는 호출자에게 전달해 전체 롤백할 수 있게 한다.

입력 목록 중복, 재고 없음, 혼합 상태, 기존 예약 보존 및 일부 처리 실패의 롤백을 검증한다. Product 삭제와의 최종 원자성 연결은 TASK-005에서 완성한다.

### Commit

- `feat: 상품 삭제용 재고 배치 마감 계약 정비`

## SUB-TASK-005. Inventory 상태에 따른 신규 예약 판정

### 참고 문서

I1, I3, A6, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/application/ReserveInventoryUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/ReserveInventoryUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/ReserveInventoryApiIntegrationTest.java`

### 자세한 설명

#### 1. 예약 가능 여부

주문 흐름이 전달한 항목에 대해 Inventory 상태와 실제 가용 수량으로 신규 예약 가능 여부를 판단한다. ProductApi에 별도로 상품 판매 상태를 묻는 호출을 제거한다.

| 조건 | 결과 |
|---|---|
| ACTIVE이고 가용 수량 충분 | 예약 허용 |
| ACTIVE지만 가용 수량 부족 | 기존 부족 수량 목록 반환 |
| 연결 재고 없음 | 재고 미존재 오류 |
| CLOSING 또는 CLOSED | 신규 예약 거절 |

#### 2. 상품 검증과 잠금

상품 존재·미삭제 검증은 상위 주문 흐름이 Product 루트를 보유한 상태에서 수행한다. 예약 API 단독 호출에서도 필요한 상품 검증은 Product 배치 API를 통해 Inventory 잠금보다 먼저 수행하도록 호출 계약을 명시한다. Inventory 잠금 이후 Product 잠금을 새로 얻지 않는다.

SUB-TASK-001의 공통 저장소 기능으로 Inventory 루트를 순서대로 잠그고 상태·가용 수량을 재검증한 뒤 예약한다. 동일 주문의 중복 예약 거절, 모든 부족 항목 반환 및 전 항목 성공·실패 원자성을 기존 테스트로 검증한다.

### Commit

- `refactor: Inventory 상태와 가용 수량에 따른 신규 예약 판정`

## SUB-TASK-006. 판매 제어 경쟁과 기존 예약 보존 통합 검증

### 참고 문서

I3, A8, T1

### 변경 대상

- `src/test/java/com/ecommerce/project/inventory/InventorySalesConcurrencyIntegrationTest.java`
- `src/test/java/com/ecommerce/project/inventory/ConfirmInventoryReservationApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/inventory/ReleaseInventoryReservationApiIntegrationTest.java`

### 자세한 설명

#### 1. 두 트랜잭션의 실행 순서별 결과

MySQL에서 래치 등으로 두 요청의 실행 순서를 제어하고 다음 결과를 검증한다.

| 경쟁 상황 | 기대 결과 |
|---|---|
| 판매 중지가 먼저 완료 | 뒤의 신규 예약 거절 |
| 신규 예약이 먼저 완료 | 해당 예약을 유지한 채 판매 중지 후 CLOSING |
| 같은 재고 묶음을 서로 반대 순서로 예약 | 공통 Inventory ID 순서로 잠금 확보 |
| 판매 재개와 상품 삭제 상태 변경 | Product → Inventory 잠금 순서와 미삭제 재검증 유지 |

상품 삭제 유스케이스를 통한 최종 경쟁 검증은 TASK-005에서 수행한다. 이 Sub-Task에서는 해당 루트 잠금 참여와 상태 재검증을 확인한다. SQL·실행계획·잠금 대기 관계와 최종 상태를 함께 확인한다.

#### 2. 기존 예약 종료

CLOSING의 마지막 RESERVED 예약이 확정·해제되면 남은 총 재고와 무관하게 CLOSED로 전환되는지 검증한다. 판매 중지가 기존 예약을 취소하지 않으며 확정·해제 규칙과 이력이 유지되는지 확인한다.

### Commit

- `test: 판매 제어와 신규 예약 경쟁 및 기존 예약 종료 검증`

## 최종 검증 조건

- [ ] ACTIVE라도 수량 부족이면 예약 실패하고 CLOSED/CLOSING은 신규 예약을 거절한다.
- [ ] 재개는 삭제 여부 검증 후 같은 Inventory를 사용하며 기존 수량·이력을 유지한다.
- [ ] 삭제용 배치 마감은 없음/CLOSING/CLOSED를 허용하고 ID 정렬 잠금 순서를 지킨다.
- [ ] 중지↔예약·복수 재고 역순 예약 MySQL 검증과 영향 테스트·빌드가 통과한다.

