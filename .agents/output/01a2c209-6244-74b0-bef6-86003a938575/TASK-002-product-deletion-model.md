# 상품 삭제 모델과 공개 조회·잠금 구현 계획

## 작업 정보

- task_id: TASK-002
- depends_on: [TASK-001]
- branch_name: v1/feat/refactor-new-domain-rule-task-002
- worktree: .worktree/01a2c209-6244-74b0-bef6-86003a938575/task-002

## 목적

상품과 Variant는 생성 즉시 미삭제(ACTIVE)가 되고 판매 여부는 재고에서 결정한다. 다른 모듈에는 상품명·가격 또는 존재·삭제 여부·판매자 정보만 제공한다.

## 작업 범위

Product/Variant Root 행위, 공개 상품 조회 API, 모든 일반 변경의 삭제 차단, Product 잠금과 V10 변환을 구현한다. 삭제 시 재고 마감은 TASK-005, 복구 HTTP 진입점은 TASK-006에서 완성한다.

## 참고 문서

- 문서 Key의 경로: [참고 문서](notes/references.md)
- 선행 필독: [변경 분석과 공통 구현 규칙](notes/change-analysis.md)
- 이 Task의 근거: P1, P2, P3, I3, A2, A3, A4, A6, A8, A9, T1

## SUB-TASK-001. Product·Variant 삭제·복구 도메인 모델

### 참고 문서

P1, P2, A3, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/product/internal/domain/Product.java`
- `src/main/java/com/ecommerce/project/product/internal/domain/Variant.java`
- `src/main/java/com/ecommerce/project/product/internal/domain/ProductStatus.java`
- `src/main/java/com/ecommerce/project/product/internal/domain/VariantStatus.java`
- `src/test/java/com/ecommerce/project/product/internal/domain/ProductTest.java`
- `src/test/java/com/ecommerce/project/product/internal/domain/VariantTest.java`

### 자세한 설명

#### 1. 상태와 행위

상품·Variant를 생성하면 미삭제 상태인 `ACTIVE`가 된다. 상태는 판매 여부 대신 삭제 여부만 나타낸다.

| 요청 | 상태 변경 | 함께 보존할 내용 |
|---|---|---|
| Product 삭제·복구 | 해당 Product만 `ACTIVE ↔ DELETED` | 하위 Variant의 개별 삭제 상태 |
| Variant 삭제·복구 | 해당 Variant만 `ACTIVE ↔ DELETED` | 기존 ID·옵션 조합·Inventory 연결 |

Root에 `delete()`, `restore()`, `deleteVariant()`, `restoreVariant()` 행위를 둔다. Variant 복구는 상위 Product가 미삭제인 경우에만 허용한다. 복구 시 이름·옵션·가격 불변식을 검증하되 Variant 존재나 재고 수량을 Product 복구 조건으로 요구하지 않는다.

#### 2. Aggregate 내부 보호와 검증

삭제 Product의 일반 변경과 삭제 Variant의 가격 변경을 Root에서 거절한다. 삭제 Variant도 옵션 조합 중복 및 OptionValue 사용 여부 검사에 포함하며 기존 조합은 교체하지 않는다. 상태 전이·자식 상태 보존·옵션 참조 보존·예외 후 상태 불변을 단위 테스트한다.

enum 변경으로 컴파일이 깨지는 기존 호출자는 같은 커밋에서 최소한으로 새 Root 행위에 연결하고 준비 데이터를 수정한다. Application의 전체 경로 검증과 구 HTTP 계약 정리는 SUB-TASK-006에서 수행한다.

### Commit

- `refactor: 상품과 Variant의 삭제 복구 도메인 모델 정비`

## SUB-TASK-002. Product 루트 잠금과 삭제 포함 조회 저장소

### 참고 문서

P3, I3, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/product/internal/persist/ProductRepository.java`
- `src/test/java/com/ecommerce/project/product/internal/persist/ProductRepositoryTest.java`

### 자세한 설명

#### 1. 조회와 잠금 분리

Application이 Product ID로 루트 행을 잠글 수 있도록 Repository 조회를 제공한다. Variant ID로 시작하면 먼저 소유 Product ID를 찾고, 루트 잠금 후 같은 트랜잭션에서 소유 관계·상태를 다시 조회한다.

여러 Product는 ID 중복을 제거하고 오름차순으로 루트 행을 하나씩 잠근다. 옵션·Variant 등 내부 객체는 루트 잠금 확보 후 읽거나 변경한다. 조인 쿼리의 `ORDER BY`만으로 잠금 순서가 보장된다고 판단하지 않는다.

#### 2. 삭제 데이터 접근과 검증

삭제 확인·복구·기존 이력 처리에서도 조회할 수 있도록 삭제 포함 조회를 유지한다. 전역 `@Where` 등으로 삭제 데이터를 일괄 숨기지 않는다. 일반 이용의 삭제 차단은 각 유스케이스에서 수행한다.

MySQL에서 두 트랜잭션을 겹쳐 같은 Product 변경이 직렬화되는지 확인한다. 복수 루트 잠금의 SQL·잠금 대기와 삭제 데이터 조회 결과를 검증한다.

### Commit

- `feat: Product 루트 잠금과 삭제 포함 조회 지원`

## SUB-TASK-003. 재고용 Variant 조회 API 계약 변경

### 참고 문서

P3, I3, A2, A6, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/product/api/GetInventoryVariantApi.java`
- `src/main/java/com/ecommerce/project/product/api/request/GetInventoryVariantReq.java`
- `src/main/java/com/ecommerce/project/product/api/response/GetInventoryVariantRes.java`
- `src/main/java/com/ecommerce/project/product/internal/application/GetInventoryVariantApiImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/CreateInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/UpdateInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/CloseInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/ResumeInventoryUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/product/internal/application/GetInventoryVariantApiImplTest.java`

### 자세한 설명

#### 1. 입력과 반환 정보

Inventory 모듈이 Variant ID를 전달하면 Product 모듈은 해당 상품·Variant의 소유권과 삭제 여부 확인에 필요한 값을 반환한다.

| 구분 | 내용 |
|---|---|
| 입력 | Variant ID |
| 반환 | `productId`, `sellerId`, `productDeleted`, `variantDeleted` |
| 제거 | 판매 의미의 `productOnSale`, `variantActive` |

소유권 확인용 조회는 삭제 대상도 조회할 수 있다. 반환값에 Entity나 판매 가능 여부는 포함하지 않는다. 대상이 없으면 기존 미존재 오류 방식으로 처리한다.

#### 2. 소비자와 검증

기존 재고 생성·정정·중지·재개 소비자 및 테스트를 새 반환 모델에 맞춘다. 생성·재개에서는 미삭제를 검증하고 자동 복구하지 않는다. 조회가 삭제 대상도 반환한다는 이유만으로 모든 재고 유스케이스가 삭제 대상을 거절하게 만들지 않는다. 최종 판매 시작·재개 조건은 TASK-003·004에서 완성한다.

미삭제·삭제 Product/Variant 조합, 미존재, 판매자 정보 반환과 소비자의 필드 참조 변경을 검증한다.

### Commit

- `refactor: 재고용 상품 조회를 소유권과 삭제 여부 계약으로 변경`

## SUB-TASK-004. 주문용 상품 정보 조회 API 변경

### 참고 문서

P3, O3, A6, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/product/api/GetOrderableVariantApi.java`
- `src/main/java/com/ecommerce/project/product/api/request/GetOrderableVariantReq.java`
- `src/main/java/com/ecommerce/project/product/api/response/GetOrderableVariantRes.java`
- `src/main/java/com/ecommerce/project/product/internal/application/GetOrderableVariantApiImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/GetOrderableVariantUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/result/GetOrderableVariantResult.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/ReserveInventoryUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/product/internal/application/GetOrderableVariantUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/product/GetOrderableVariantApiIntegrationTest.java`

### 자세한 설명

#### 1. 조회 조건과 결과

Order가 Variant ID로 주문용 정보를 요청하면 미삭제 Product·Variant에 한해 상품 ID·Variant ID·상품명·현재 단가·옵션 이름과 값을 반환한다.

Product가 판매 중인지 또는 Inventory가 예약을 받을 수 있는지는 이 API에서 판단하지 않는다. 삭제 대상은 신규 주문 정보 조회에서 거절하고 기존 주문 정보는 OrderItem 스냅샷을 사용한다.

#### 2. 소비자와 검증

`Product.isOrderableVariant()` 등에 남은 ON_SALE 조건을 새 삭제 조건으로 전환한다. 이 API를 사용하는 재고 예약 경로도 판매 상태 검증으로 오해하지 않도록 호출 의미와 테스트를 수정한다. Inventory 상태 기반 예약 흐름의 최종 정리는 TASK-004에서 수행한다.

미삭제 대상의 스냅샷 반환, 삭제 Product·Variant 거절, 미존재 오류 및 현재 단가 반환을 검증한다. 가격 대조와 복수 상품의 일괄 잠금 사용은 TASK-007에서 완성한다.

### Commit

- `refactor: 주문용 상품 조회를 미삭제 정보 제공으로 변경`

## SUB-TASK-005. 복수 Variant의 Product 잠금 API 추가

### 참고 문서

P3, I3, A2, A6, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/product/api/LockProductVariantsApi.java`
- `src/main/java/com/ecommerce/project/product/api/request/LockProductVariantsReq.java`
- `src/main/java/com/ecommerce/project/product/api/response/LockProductVariantsRes.java`
- `src/main/java/com/ecommerce/project/product/internal/application/LockProductVariantsApiImpl.java`
- `src/test/java/com/ecommerce/project/product/internal/application/LockProductVariantsApiImplTest.java`
- `src/test/java/com/ecommerce/project/product/LockProductVariantsApiIntegrationTest.java`

### 자세한 설명

#### 1. 입력과 반환 정보

재고 생성·판매 재개·주문 생성 흐름이 Variant ID 목록을 전달하면, 해당 Product들을 잠근 상태에서 다시 읽은 정보를 반환한다.

| 구분 | 내용 |
|---|---|
| 입력 | Variant ID 목록 |
| 반환 | Variant별 productId·sellerId·삭제 여부·현재 단가·상품명·옵션 스냅샷 |
| 잠금 범위 | 각 Variant가 속한 Product 루트 |

API는 호출자의 트랜잭션에 참여하고 반환 후에도 트랜잭션 종료까지 잠금을 유지한다. 호출자는 반환값으로 존재·소유권·미삭제 조건을 목적에 맞게 검증한다.

#### 2. 처리 순서와 검증

1. 요청한 Variant들의 Product ID를 식별한다.
2. Product ID 중복을 제거하고 오름차순으로 루트를 잠근다.
3. 잠금 뒤 소유 관계·삭제 상태·가격을 다시 읽어 반환한다.

잠금 전 일반 조회의 상태나 가격을 결과로 재사용하지 않는다. 일반 조회 API를 호출하는 것으로 잠금 검증을 대신하지 않는다. 중복 Variant·같은 상품의 여러 Variant·서로 다른 상품·미존재 입력을 검증하고, MySQL에서 잠금이 호출자 트랜잭션 종료까지 유지되는지 확인한다.

실제 생성·재개·주문 흐름의 적용은 TASK-003·004·007에서 수행한다.

### Commit

- `feat: 복수 Variant의 Product 루트 잠금 API 추가`

## SUB-TASK-006. 일반 변경 유스케이스와 구 상태 API 정리

### 참고 문서

P1, P3, A4, A6, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/product/internal/application/AddVariantUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/UpdateProductUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/UpdateVariantPriceUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/AddOptionUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/AddOptionValueUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/RenameOptionUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/RenameOptionValueUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/DeleteOptionUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/DeleteOptionValueUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/ChangeProductStatusUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/ChangeVariantStatusUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/ChangeVariantStatusUseCaseFacade.java`
- `src/main/java/com/ecommerce/project/product/internal/application/ResumeProductUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/presentation/controller/ProductController.java`
- `src/main/java/com/ecommerce/project/product/internal/exception/ProductErrorCode.java`
- `src/test/java/com/ecommerce/project/product/internal/presentation/controller/ProductControllerTest.java`

### 자세한 설명

#### 1. 일반 변경 경로

판매자가 상품 정보·옵션·Variant를 변경할 때 활성 판매자·소유권을 확인하고 Product 루트를 잠근다. 잠금 뒤 대상 관계와 미삭제 조건을 검증한 다음 Root 행위를 호출한다. SUB-TASK-002의 저장소 잠금을 모든 관련 변경 경로가 사용하도록 연결한다.

삭제 상품의 일반 변경과 삭제 Variant의 가격 변경을 거절한다. 상품명 유일성은 삭제 상품까지 검사하고, 삭제 Variant가 참조하는 옵션값도 사용 중인 값으로 취급한다.

#### 2. 구 상태 변경 계약 정리

구 상품·Variant 판매 상태 변경 HTTP 진입점은 제거한다. 기존 삭제·재개 호출자의 컴파일 호환 전환을 점검하고 새 삭제 모델에 맞춰 정리한다. 삭제 시 재고 마감은 TASK-005, 명시적 복구 HTTP 진입점과 남은 구 계약 제거는 TASK-006에서 완성한다. 중간 결과를 운영에 배포하지 않는다.

#### 3. 검증

각 기존 Application 테스트에 삭제 대상 거부·다른 소유자 거부·루트 잠금 사용을 반영한다. 전체 enum 참조와 통합 테스트 준비 데이터를 `rg`로 추적해 수정하고 구 판매 상태 HTTP 계약이 제거되었는지 확인한다.

### Commit

- `refactor: 삭제 상품 변경 차단과 구 판매 상태 진입점 정리`

## SUB-TASK-007. 상품 상태 스키마와 기존 데이터 전환

### 참고 문서

P3, I3, A8, A9, T1

### 변경 대상

- `src/main/resources/db/migration/V10__separate_product_deletion_from_sales.sql`
- `src/test/java/com/ecommerce/project/product/ProductDeletionModelMigrationIntegrationTest.java`

### 자세한 설명

#### 1. 스키마와 변환 정책

새 Product·Variant 상태 값인 ACTIVE/DELETED에 맞는 CHECK 제약을 적용한다. 기존 상태 데이터가 있는 경우의 변환 정책은 기존 계획의 승인 대상 제안을 유지한다.

기존 판매 중지 조건을 먼저 사용해 연결 Inventory의 중지를 보존한 뒤 Product·Variant 상태를 ACTIVE로 변환한다. STOPPED만으로 삭제 의도를 판단할 수 없으므로 자동 DELETED 변환을 하지 않는다. 재고를 자동 생성하거나 기존 ID·옵션 조합·이력을 바꾸지 않는다.

재고 총량 데이터 변환은 TASK-001에서 제외한 상태를 유지한다. 이 Sub-Task는 상품 상태의 스키마·데이터 전환만 다룬다.

#### 2. 검증

빈 DB 적용과 기존 상태 조합의 업그레이드를 MySQL에서 검증한다. Product ON_SALE/STOPPED × Variant ACTIVE/STOPPED × Inventory 없음/ACTIVE/CLOSING/CLOSED 조합에서 기존 판매 중지와 참조가 보존되는지 확인한다. 새 enum 저장·조회 및 CHECK 제약도 검증한다. 마이그레이션 번호는 실행 시 현재 버전과 충돌 여부를 확인한다.

### Commit

- `feat: 상품 삭제 상태 스키마와 판매 중지 보존 전환 추가`

## 최종 검증 조건

- [ ] Product·Variant는 ACTIVE로 생성되고 삭제·복구가 상대 Aggregate와 자식 상태를 바꾸지 않는다.
- [ ] 삭제 Variant의 조합과 옵션 참조가 보존되며 중복 생성·사용 옵션 변경을 계속 거부한다.
- [ ] 일반 변경 경로 및 공개 조회 소비자가 새 상태와 Product 루트 잠금 계약을 사용한다.
- [ ] V10이 기존 판매 중지를 보존하고 모든 새 enum 매핑·기존 테스트·모듈 경계·빌드가 통과한다.

