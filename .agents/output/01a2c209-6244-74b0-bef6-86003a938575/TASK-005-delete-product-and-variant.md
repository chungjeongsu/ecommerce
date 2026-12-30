# 상품·Variant 논리 삭제와 재고 마감 구현 계획

## 작업 정보

- task_id: TASK-005
- depends_on: [TASK-004]
- branch_name: v1/feat/refactor-new-domain-rule-task-005
- worktree: .worktree/01a2c209-6244-74b0-bef6-86003a938575/task-005

## 목적

판매자가 상품 또는 Variant 삭제를 요청하면 연결 재고의 신규 판매 접수를 중지하고 대상을 DELETED로 표시한다. 진행 중인 예약은 유지한다. 상품 삭제는 하위 Variant의 개별 삭제 상태를 덮어쓰지 않는다.

## 작업 범위

DELETE 상품·Variant 유스케이스와 응답을 완성한다. 두 API는 재고 마감·삭제 원자성이라는 같은 책임을 공유한다.

## 참고 문서

- 문서 Key의 경로: [참고 문서](notes/references.md)
- 선행 필독: [변경 분석과 공통 구현 규칙](notes/change-analysis.md)
- 이 Task의 근거: P1, P3, I3, A4, A6, A8, T1

Sub-Task는 아래 순서로 진행한다. 각 구현 커밋에는 해당 행위의 테스트를 포함한다. 타입·공개 계약 변경으로 컴파일이 깨지는 직접 소비자 수정은 같은 커밋에 포함하고, 롤백·동시성 검증은 해당 협력이 연결된 뒤 수행한다.

## SUB-TASK-001. Variant 삭제와 기존 Facade 제거

### 참고 문서

P1, P3, I3, A4, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/product/internal/application/DeleteVariantUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/result/DeleteVariantResult.java`
- `src/main/java/com/ecommerce/project/product/internal/application/ChangeVariantStatusUseCaseFacade.java`
- `src/test/java/com/ecommerce/project/product/internal/application/DeleteVariantUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/product/internal/application/ChangeVariantStatusUseCaseFacadeTest.java`

### 자세한 설명

판매자가 Variant 삭제를 요청하면 DeleteVariantUseCaseImpl이 아래 순서를 직접 수행한다.

1. 활성 판매자 권한을 확인한다.
2. Product 루트를 잠그고 소유권·대상 관계·삭제 가능 상태를 검증한다.
3. StartClosingInventoryApi로 연결 재고를 마감한다.
4. Product Root의 deleteVariant()로 논리 삭제하고 대상 ID·DELETED를 반환한다.

삭제 Product 아래 Variant의 신규 삭제는 거부하고 Product 복구를 먼저 요구한다. 재고 없음·CLOSING·CLOSED는 정상 마감 결과이고, 기존 예약이 남아 CLOSING인 상태에서도 삭제는 성공한다.

이 유스케이스가 단일 트랜잭션을 소유하고 Inventory API는 여기에 참여한다. 기존 ChangeVariantStatusUseCaseFacade와 전용 테스트는 제거한다. 구 상태 변경 UseCase·Facade 경유와 Bean 참조를 정리하며, 기존 권한·상태 검증 및 마감 실패 시 논리 삭제를 수행하지 않는 시나리오를 삭제 유스케이스 단위 테스트로 옮긴다.

### Commit

- `feat: Variant 삭제를 직접 처리하고 기존 상태 변경 Facade 제거`

## SUB-TASK-002. Product 삭제와 전체 연결 재고 마감

### 참고 문서

P1, P3, I3, A4, A8, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/product/internal/application/DeleteProductUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/result/DeleteProductResult.java`
- `src/test/java/com/ecommerce/project/product/internal/application/DeleteProductUseCaseImplTest.java`

### 자세한 설명

판매자가 Product 삭제를 요청하면 활성 판매자·소유권을 검증하고 Product 루트를 잠근다. 개별 삭제된 Variant까지 포함한 모든 Variant의 연결 재고를 배치 마감한 뒤 Product.delete()를 호출한다.

Product만 DELETED로 변경하고 하위 Variant의 개별 삭제 상태를 유지한다. 응답에는 Product ID·DELETED를 담는다. 재고 없음·이미 마감 상태·RESERVED가 남아 있는 CLOSING은 삭제를 막지 않는다.

DeleteProductUseCaseImpl이 배치 마감과 논리 삭제를 같은 트랜잭션으로 조합한다. Facade를 추가하지 않는다. 전체 Variant 전달, 자식 상태 보존, 마감 실패 시 Product 삭제 미수행을 단위 테스트한다.

### Commit

- `feat: Product 삭제와 전체 연결 재고 마감 조합`

## SUB-TASK-003. 삭제 HTTP 응답과 입력·오류 검증

### 참고 문서

P3, A7, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/product/internal/presentation/controller/ProductController.java`
- `src/main/java/com/ecommerce/project/product/internal/presentation/response/DeleteProductRes.java`
- `src/main/java/com/ecommerce/project/product/internal/presentation/response/DeleteVariantRes.java`
- `src/test/java/com/ecommerce/project/product/DeleteProductApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/product/DeleteVariantApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/product/internal/presentation/controller/ProductControllerTest.java`

### 자세한 설명

기존 DELETE 상품·Variant 진입점을 각 삭제 유스케이스에 연결하고 대상 ID와 DELETED를 반환하도록 응답 변환을 정비한다. 기존 입력 방식과 오류 응답 형식을 유지한다.

각 API에서 정상 삭제, 잘못된 입력, 미존재, 비활성 판매자, 다른 소유자 및 허용하지 않는 삭제 상태를 검증한다. 미삭제·개별 삭제 Variant 혼합 상품을 삭제해 하위 상태가 유지되는지도 확인한다. 단위 테스트의 협력 호출 검증을 반복하기보다 실제 HTTP 입력·결과를 확인한다.

### Commit

- `test: 상품과 Variant 삭제 HTTP 계약 검증`

## SUB-TASK-004. 재고 마감과 논리 삭제의 전체 롤백 검증

### 참고 문서

P3, I3, A8, T1

### 변경 대상

- `src/test/java/com/ecommerce/project/product/ProductDeletionTransactionIntegrationTest.java`

### 자세한 설명

MySQL에서 여러 연결 재고 중 후반 마감에 실패를 주입한다. 이미 마감한 앞선 Inventory와 Product·Variant 상태가 모두 원래대로 돌아오는지 확인한다.

반대로 RESERVED가 남아 CLOSING이 된 것은 실패가 아니므로 삭제가 커밋되는지 검증한다. 재고 없음·이미 마감된 재고의 정상 처리와 실제 마감 예외를 구분한다. 테스트는 실제 트랜잭션 경계를 통해 전체 롤백을 확인한다.

### Commit

- `test: 상품 삭제와 배치 재고 마감의 전체 롤백 검증`

## SUB-TASK-005. 삭제 경쟁과 기존 주문·예약 이력 보존 검증

### 참고 문서

P3, I3, A8, T1

### 변경 대상

- `src/test/java/com/ecommerce/project/product/ProductDeletionConcurrencyIntegrationTest.java`
- `src/test/java/com/ecommerce/project/inventory/CreateInventoryDeletionConcurrencyIntegrationTest.java`
- `src/test/java/com/ecommerce/project/product/ProductDeletionHistoryIntegrationTest.java`

### 자세한 설명

MySQL에서 삭제↔재고 생성·판매 재개·신규 주문을 각각 양쪽 순서로 실행한다. Product → Inventory 잠금 순서를 확인하고 삭제가 선행하면 신규 이용이 거절되는지 검증한다. 예약이 선행하면 기존 예약을 보존한 채 삭제되는지 확인한다.

삭제 후에도 기존 결제 성공의 예약 확정과 최종 실패의 예약 해제가 가능해야 한다. OrderItem 스냅샷·옵션값 참조·삭제 상품을 포함한 상품명 중복 검사를 확인한다. SQL·잠금 대기와 최종 상태를 함께 점검한다.

### Commit

- `test: 상품 삭제 경쟁과 기존 주문 예약 이력 보존 검증`

## 최종 검증 조건

- [ ] DELETE 응답과 저장 상태가 DELETED이며 상품 삭제는 자식 상태를 보존한다.
- [ ] 재고 없음·CLOSING/CLOSED·기존 예약 존재를 정상 삭제로 처리한다.
- [ ] 부분 마감 실패는 전체 롤백되고 삭제 후 기존 예약 확정·해제가 가능하다.
- [ ] 기존 ChangeVariantStatusUseCaseFacade와 전용 테스트가 제거되고, 삭제 유스케이스가 재고 마감·논리 삭제를 단일 트랜잭션으로 직접 처리한다.
- [ ] MySQL 삭제↔생성·재개·주문 경쟁, 관련 API·트랜잭션 테스트와 빌드가 통과한다.

