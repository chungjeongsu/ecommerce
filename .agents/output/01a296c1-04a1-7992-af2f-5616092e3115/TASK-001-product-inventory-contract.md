# 재고용 상품 조회 공개 API 구현 계획

## 작업 정보

- task_id: TASK-001
- depends_on: []
- branch_name: v1/feat/inventory-api-v1-task-001
- worktree: .worktree/01a296c1-04a1-7992-af2f-5616092e3115/task-001

## 목적

Inventory가 Variant의 존재·소유자·판매 상태를 Product의 공개 계약으로 확인할 수 있게 한다.

## 작업 범위

- Product `GetInventoryVariantApi`는 variantId로 sellerId, Variant 활성 여부, Product 판매 여부를 반환한다. 존재하지 않으면 구분 가능한 오류를 반환한다.
- 기존 `GetOrderableVariantApi`는 예약 시 재사용한다.
- 기존 `UserApi.authorizeSeller`는 그대로 재사용한다.

## 참고 문서

- D1: `.agents/infos/domain/inventory/usecase.md` — 생성·재개 시 Variant 확인과 예약 시 판매 가능 상태 확인
- P1: `.agents/infos/domain/product/aggregate-root.md` — Product 소유자와 판매 상태
- P2: `.agents/infos/domain/product/internal-object.md` — Variant 상태
- A1: `.agents/infos/architecture/convention/api/api.md` — 모듈 공개 계약과 DTO 분리
- A2: `.agents/infos/architecture/module/spring-modulith.md` — 다른 모듈의 공개 API를 통한 호출
- T1: `.agents/infos/testing/test.md` — 공개 계약 검증

## SUB-TASK-001. 상품 조회 공개 계약 정의

### 참고 문서

D1, P1, P2, A1, A2

### 변경 대상

- `src/main/java/com/ecommerce/project/product/api/GetInventoryVariantApi.java`
- `src/main/java/com/ecommerce/project/product/api/request/GetInventoryVariantReq.java`
- `src/main/java/com/ecommerce/project/product/api/response/GetInventoryVariantRes.java`

### 자세한 설명

Variant ID를 입력받아 판매자 ID, Product 판매 여부, Variant 활성 여부를 돌려주는 계약을 정의한다.
Product 내부 Entity와 상태 enum은 공개 응답에 포함하지 않는다.

### Commit

- `feat: 재고용 상품 조회 공개 계약 정의`

## SUB-TASK-002. Variant 조회 저장소 구현

### 참고 문서

P1, P2, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/product/internal/persist/ProductRepository.java`
- `src/test/java/com/ecommerce/project/product/internal/persist/ProductRepositoryTest.java`

### 자세한 설명

Variant ID로 소유 Product를 조회한다. 
존재하지 않는 Variant는 빈 조회 결과로 구분한다. 
실제 데이터베이스를 사용하는 저장소 테스트로 Variant와 Product 연결을 확인한다.

### Commit

- `feat: 재고용 상품 조회 저장소 구현`

## SUB-TASK-003. 상품 조회 공개 API 구현

### 참고 문서

D1, P1, P2, A1, A2, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/product/internal/application/GetInventoryVariantApiImpl.java`
- `src/test/java/com/ecommerce/project/product/internal/application/GetInventoryVariantApiImplTest.java`

### 자세한 설명

공개 요청의 Variant ID를 검증한 뒤 저장소 결과를 공개 응답으로 변환한다. 
판매자 ID와 두 판매 상태를 올바르게 반환하고 Variant가 없으면 구분 가능한 오류를 반환한다.

### Commit

- `feat: 재고용 상품 조회 공개 기능 구현`

## 최종 검증 조건

- 새 조회 계약이 존재하지 않는 Variant, 소유자, Product 판매 상태와 Variant 활성 상태를 구분한다.
- Inventory는 Product의 공개 API만 참조하며 Product 내부 구현에 의존하지 않는다.
