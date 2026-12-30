# 상품·Variant 명시적 복구 API 구현 계획

## 작업 정보

- task_id: TASK-006
- depends_on: [TASK-005]
- branch_name: v1/feat/refactor-new-domain-rule-task-006
- worktree: .worktree/01a2c209-6244-74b0-bef6-86003a938575/task-006

## 목적

판매자가 삭제한 상품이나 Variant를 복구하면 해당 대상만 ACTIVE가 된다. 상품 복구 뒤에도 개별 삭제 Variant는 DELETED이고, Inventory는 별도 판매 재개 요청 전까지 기존 상태를 유지한다.

## 작업 범위

상품·Variant 복구 유스케이스·HTTP API를 추가하고 구 상품 판매 상태 변경 API와 혼동되는 ResumeProduct 이름을 정리한다.

## 참고 문서

- 문서 Key의 경로: [참고 문서](notes/references.md)
- 선행 필독: [변경 분석과 공통 구현 규칙](notes/change-analysis.md)
- 이 Task의 근거: P1, P2, P3, I3, A4, A7, A10, T1

Sub-Task는 아래 순서로 진행한다. 각 구현 커밋에는 해당 행위의 테스트를 포함한다. 타입·공개 계약 변경으로 컴파일이 깨지는 직접 소비자 수정은 같은 커밋에 포함하고, 롤백·동시성 검증은 해당 협력이 연결된 뒤 수행한다.

## SUB-TASK-001. Product 복구 유스케이스

### 참고 문서

P1, P3, A4, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/product/internal/application/usecase/RestoreProductUseCase.java`
- `src/main/java/com/ecommerce/project/product/internal/application/command/RestoreProductCommand.java`
- `src/main/java/com/ecommerce/project/product/internal/application/result/RestoreProductResult.java`
- `src/main/java/com/ecommerce/project/product/internal/application/RestoreProductUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/product/internal/application/RestoreProductUseCaseImplTest.java`

### 자세한 설명

판매자가 Product 복구를 요청하면 활성 판매자·소유권을 확인하고 Product 루트를 잠근 뒤 Root의 restore()를 호출한다. DELETED 상품만 대상으로 하며 Product 불변식을 재검증한다.

상품만 ACTIVE로 바꾸고 하위 Variant의 개별 삭제 상태를 유지한다. Variant 수·상태나 재고 수량을 복구 조건으로 요구하지 않는다. Inventory API를 호출하거나 판매를 자동 재개하지 않는다.

Command·Result·UseCase와 구현을 함께 작성하고 성공·미존재·권한·소유권·미삭제 대상·불변식 위반을 단위 테스트한다.

### Commit

- `feat: Product 복구 유스케이스 구현`

## SUB-TASK-002. Variant 복구 유스케이스

### 참고 문서

P1, P2, P3, A4, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/product/internal/application/usecase/RestoreVariantUseCase.java`
- `src/main/java/com/ecommerce/project/product/internal/application/command/RestoreVariantCommand.java`
- `src/main/java/com/ecommerce/project/product/internal/application/result/RestoreVariantResult.java`
- `src/main/java/com/ecommerce/project/product/internal/application/RestoreVariantUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/product/internal/application/RestoreVariantUseCaseImplTest.java`

### 자세한 설명

판매자가 Variant 복구를 요청하면 활성 판매자·소유권을 확인하고 상위 Product 루트를 잠근다. Product가 ACTIVE이고 대상 Variant가 DELETED인지 검증한 뒤 Root의 restoreVariant()를 호출한다.

기존 옵션 조합·가격 불변식을 확인하고 해당 Variant만 ACTIVE로 전환한다. 삭제 Product를 자동 복구하거나 기존 옵션 조합·Inventory 상태를 바꾸지 않는다.

정상 복구, 삭제 상위 Product, 미삭제 Variant, 소유권·대상 관계 오류와 Inventory API 미호출을 단위 테스트한다.

### Commit

- `feat: Variant 복구 유스케이스 구현`

## SUB-TASK-003. Product 복구 HTTP API

### 참고 문서

P3, A7, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/product/internal/presentation/controller/ProductController.java`
- `src/main/java/com/ecommerce/project/product/internal/presentation/request/RestoreProductReq.java`
- `src/main/java/com/ecommerce/project/product/internal/presentation/response/RestoreProductRes.java`
- `src/main/java/com/ecommerce/project/product/internal/exception/ProductErrorCode.java`
- `src/test/java/com/ecommerce/project/product/RestoreProductApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/product/internal/presentation/controller/ProductControllerTest.java`

### 자세한 설명

제안 경로 POST /products/{productId}/restore를 Product 복구 유스케이스에 연결한다. 기존 상품 API와 같은 판매자 입력 방식·검증을 적용하고 결과를 상품 ID·ACTIVE 응답으로 변환한다.

잘못된 입력·미존재·권한·소유권·미삭제 대상의 오류와 정상 복구를 HTTP 테스트로 검증한다. 하위 Variant 상태가 유지되고 재고 판매 상태가 변경되지 않는지 확인한다.

### Commit

- `feat: Product 복구 HTTP API 추가`

## SUB-TASK-004. Variant 복구 HTTP API

### 참고 문서

P3, A7, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/product/internal/presentation/controller/ProductController.java`
- `src/main/java/com/ecommerce/project/product/internal/presentation/request/RestoreVariantReq.java`
- `src/main/java/com/ecommerce/project/product/internal/presentation/response/RestoreVariantRes.java`
- `src/main/java/com/ecommerce/project/product/internal/exception/ProductErrorCode.java`
- `src/test/java/com/ecommerce/project/product/RestoreVariantApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/product/internal/presentation/controller/ProductControllerTest.java`

### 자세한 설명

제안 경로 POST /variants/{variantId}/restore를 Variant 복구 유스케이스에 연결한다. Variant ID·판매자 입력을 검증하고 대상 ID·ACTIVE를 반환한다.

정상 복구, 잘못된 입력, 미존재, 권한·소유권, 미삭제 Variant와 삭제 상위 Product의 오류 응답을 확인한다. 상위 상품과 Inventory를 자동 변경하지 않는지도 검증한다.

### Commit

- `feat: Variant 복구 HTTP API 추가`

## SUB-TASK-005. 구 상태 변경 계약 제거와 복구 후 이용 흐름 검증

### 참고 문서

P3, I3, A2, A7, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/product/internal/application/ResumeProductUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/ChangeProductStatusUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/ChangeVariantStatusUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/usecase/ResumeProductUseCase.java`
- `src/main/java/com/ecommerce/project/product/internal/application/usecase/ChangeProductStatusUseCase.java`
- `src/main/java/com/ecommerce/project/product/internal/application/usecase/ChangeVariantStatusUseCase.java`
- `src/test/java/com/ecommerce/project/product/RestoreProductApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/product/RestoreVariantApiIntegrationTest.java`

### 자세한 설명

명시적 복구 API로 대체된 구 /status DTO·UseCase·ResumeProduct 관련 계약·구현·테스트를 전체 참조 조사 후 제거하거나 Restore 이름으로 전환한다. TASK-005에서 이미 제거한 Facade를 재도입하지 않는다. 참조가 남은 Command·Result·Response도 함께 정리한다.

삭제 상품명·옵션 조합 중복과 기존 OrderItem 스냅샷 보존을 확인한다. 복구 후 Inventory가 CLOSED라면 주문은 거절되고 별도 Inventory 판매 재개 후 주문할 수 있는지 통합 검증한다. 상품·재고 모듈 경계와 관련 회귀 테스트·빌드를 확인한다.

### Commit

- `refactor: 구 상품 상태 변경 계약 제거와 복구 이용 흐름 검증`

## 최종 검증 조건

- [ ] Product 복구가 자식 삭제 상태를 유지하며 Variant 복구는 미삭제 상위 Product에서만 성공한다.
- [ ] 복구가 Inventory 상태·수량·예약을 변경하지 않는다.
- [ ] 구 판매 상태 변경 API가 남지 않고 신규 복구 API의 입력·오류·응답 통합 테스트가 통과한다.
- [ ] 상품/재고 관련 회귀 테스트·모듈 경계와 빌드가 통과한다.

