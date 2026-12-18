# Variant 추가 API 구현 계획

## 작업 정보

- task_id: TASK-007
- depends_on: [TASK-001, TASK-003]
- 상태: UseCase 기존·HTTP 신규

## 목적

옵션값 조합과 가격으로 실제 판매 단위를 만든다.
첫 Variant 생성 이후에는 Product에 새 Option을 추가할 수 없다. 기존 Option에 OptionValue를 추가하는 행위는 계속 허용한다.

## API

- 경로 또는 계약: `POST /products/{productId}/variants`
- 입력: sellerId, productId, 0원 이상 가격, OptionValue ID 목록
- 성공: 각 Option에서 값 하나씩 고른 STOPPED Variant를 저장하고 생성된 variantId를 반환한다.
- 거부: 값의 소속이 다르거나 한 Option의 값이 중복되거나 필요한 Option이 빠졌거나 같은 조합의 Variant가 있으면 거부한다.

## 참고 문서

- D1: `.agents/infos/domain/product/aggregate-root.md`
- D2: `.agents/infos/domain/product/internal-object.md`
- D3: `.agents/infos/domain/product/usecase.md` — PRD-AGG-014~016; PRD-OBJ-005~007; PRD-UC-004, 024, 028~029
- A1: `.agents/infos/architecture/convention/application/application.md`
- A2: `.agents/infos/architecture/convention/presentation/presentation.md`
- A3: `.agents/infos/architecture/convention/application/Command.md`
- A4: `.agents/infos/architecture/convention/application/Result.md`
- A5: `.agents/infos/architecture/convention/application/UseCase.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. 판매 단위 조합 규칙과 단위 테스트

### 참고 문서

- D1, D2, T1

### 변경 대상

- `Product.addVariant`, `Variant`, `ProductTest`

### 완료 조건

- 각 Option에서 값 하나씩 사용하고 중복 조합을 거부한다. 첫 Variant 생성 후 새 Option 추가 금지와 기존 OptionValue 추가 허용을 검증한다.

### Commit

- `feat: 상품 변형 조합 규칙 검증`

## SUB-TASK-002. 판매 단위 추가 유스케이스와 단위 테스트

### 참고 문서

- D3, A1, A3, A4, A5, T1

### 변경 대상

- 기존 `AddVariantUseCase`, `AddVariantUseCaseImpl`, `AddVariantCommand`, 변경할 `AddVariantResult`, `AddVariantUseCaseImplTest`

### 완료 조건

- 기존 흐름을 재사용하며 생성한 Variant를 저장하고 실제 variantId를 결과에 포함한다.

### Commit

- `feat: 상품 변형 추가 결과 보완`

## SUB-TASK-003. 판매 단위 추가 HTTP 진입점과 테스트

### 참고 문서

- A2, T1

### 변경 대상

- `AddVariantReq`, `AddVariantRes`, `ProductController`, `ProductControllerTest`, `AddVariantApiIntegrationTest`

### 완료 조건

- 가격·옵션값 ID 입력 검증, Command·Result 변환, 정상·조합 오류 응답을 검증한다.

### Commit

- `feat: 상품 변형 추가 요청과 응답 구현`

## 최종 검증 조건

- 각 SUB-TASK는 실패하는 테스트를 먼저 작성하고 해당 계층의 테스트를 통과한 뒤 커밋한다.
- 전체 API 정상·실패 흐름과 기존 Product API 회귀 테스트가 통과한다.
