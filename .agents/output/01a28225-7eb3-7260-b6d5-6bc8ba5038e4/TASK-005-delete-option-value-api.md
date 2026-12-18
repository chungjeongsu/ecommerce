# 옵션값 삭제 API 구현 계획

## 작업 정보

- task_id: TASK-005
- depends_on: [TASK-003]
- 상태: 신규 제안

## 목적

사용하지 않고 이력도 없는 옵션값을 제거한다.

## API

- 경로 또는 계약: `DELETE /products/{productId}/options/{optionId}/values/{valueId}`
- 입력: sellerId, productId, optionId, valueId
- 성공: 어떤 Variant도 참조하지 않고 삭제 후 Option에 값이 하나 이상 남으면 값을 삭제한다.
- 거부: 다른 상품·옵션의 값이거나 ACTIVE·STOPPED Variant가 참조하거나 마지막 값이면 거부한다. Variant는 물리 삭제하지 않으므로 과거 주문이 사용한 값도 해당 Variant 참조로 보호한다.

## 참고 문서

- D1: `.agents/infos/domain/product/aggregate-root.md`
- D2: `.agents/infos/domain/product/internal-object.md`
- D3: `.agents/infos/domain/product/usecase.md` — PRD-AGG-007, 018~019; PRD-UC-004, 017, 023
- A1: `.agents/infos/architecture/convention/application/application.md`
- A2: `.agents/infos/architecture/convention/presentation/presentation.md`
- A3: `.agents/infos/architecture/convention/application/Command.md`
- A4: `.agents/infos/architecture/convention/application/Result.md`
- A5: `.agents/infos/architecture/convention/application/UseCase.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. 옵션값 삭제 불변식과 단위 테스트

### 참고 문서

- D1, D2, T1

### 변경 대상

- `Product`, `Option`, `ProductTest`

### 완료 조건

- ACTIVE·STOPPED Variant가 참조하는 값과 마지막 옵션값은 삭제를 거부한다. 삭제 실패 후 원래 컬렉션이 유지됨을 검증한다.

### Commit

- `feat: 옵션값 삭제 도메인 규칙 구현`

## SUB-TASK-002. 옵션값 삭제 저장 동작과 통합 테스트

### 참고 문서

- D1, D3, T1

### 변경 대상

- `ProductRepository`, `ProductRepositoryTest`

### 완료 조건

- 미사용 OptionValue를 삭제한 뒤 다시 조회하면 해당 값이 DB에서 사라졌음을 검증한다. `orphanRemoval` 매핑이 실제로 동작하는지만 확인한다.

### Commit

- `feat: 옵션값 삭제 저장 동작 검증`

## SUB-TASK-003. 옵션값 삭제 유스케이스와 단위 테스트

### 참고 문서

- D3, A1, A3, A4, A5, T1

### 변경 대상

- `DeleteOptionValueUseCase`, `DeleteOptionValueUseCaseImpl`, `DeleteOptionValueCommand`, `DeleteOptionValueResult`, `DeleteOptionValueUseCaseImplTest`, `ProductErrorCode`

### 완료 조건

- 판매자 권한·상품 소유권·옵션값 소속을 확인한 뒤 Root 행위로 삭제한다. Variant가 값을 참조하면 주문 이력 조회 없이 거부하고 저장하지 않는다. 사용 중·마지막 값 거부를 Product 오류로 변환한다.

### Commit

- `feat: 옵션값 삭제 유스케이스 구현`

## SUB-TASK-004. 옵션값 삭제 HTTP 진입점과 테스트

### 참고 문서

- A2, T1

### 변경 대상

- `DeleteOptionValueReq`, `DeleteOptionValueRes`, `ProductController`, `ProductControllerTest`

### 완료 조건

- 삭제 요청의 입력과 성공 응답을 검증한다. Variant 사용 중·마지막 값·소속·권한 오류가 500이 아닌 의도한 HTTP 오류로 반환됨을 검증한다.

### Commit

- `feat: 옵션값 삭제 요청과 응답 구현`

## 최종 검증 조건

- 각 SUB-TASK는 실패하는 테스트를 먼저 작성하고 해당 계층의 테스트를 통과한 뒤 커밋한다.
- 전체 API 정상·실패 흐름과 기존 Product API 회귀 테스트가 통과한다.
