# 상품 삭제 요청 API 구현 계획

## 작업 정보

- task_id: TASK-012
- depends_on: [TASK-011]
- 상태: 신규 제안

## 목적

삭제 요청을 판매 중지로 처리해 기존 이력을 보존한다.

## API

- 경로 또는 계약: `DELETE /products/{productId}`
- 입력: sellerId, productId
- 성공: Product를 STOPPED로 저장한다. 상품과 Variant 행은 물리 삭제하지 않는다.
- 거부: 소유자가 아니거나 상품이 없으면 거부한다. 이미 STOPPED인 상품의 처리 결과는 상태 변경 API 규칙과 일치시킨다.

## 참고 문서

- D1: `.agents/infos/domain/product/aggregate-root.md`
- D2: `.agents/infos/domain/product/internal-object.md`
- D3: `.agents/infos/domain/product/usecase.md` — PRD-UC-004, 010, 015~017, 021
- A1: `.agents/infos/architecture/convention/application/application.md`
- A2: `.agents/infos/architecture/convention/presentation/presentation.md`
- A3: `.agents/infos/architecture/convention/application/Command.md`
- A4: `.agents/infos/architecture/convention/application/Result.md`
- A5: `.agents/infos/architecture/convention/application/UseCase.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. 상품 삭제 요청 유스케이스와 테스트

### 참고 문서

- D3, A1, A3, A4, A5, T1

### 변경 대상

- `DeleteProductUseCase`, `DeleteProductUseCaseImpl`, `DeleteProductCommand`, `DeleteProductResult`, `DeleteProductUseCaseImplTest`

### 완료 조건

- TASK-011의 판매 중지 흐름을 재사용한다. Product·Variant·주문 이력은 물리 삭제하지 않는다.

### Commit

- `feat: 상품 삭제 요청 유스케이스 구현`

## SUB-TASK-002. 상품 삭제 HTTP 진입점과 테스트

### 참고 문서

- A2, T1

### 변경 대상

- `DeleteProductReq`, `DeleteProductRes`, `ProductController`, `ProductControllerTest`

### 완료 조건

- 삭제 요청이 STOPPED로 연결되고 소유권·상품 없음 오류를 반환하며 행이 보존됨을 검증한다.

### Commit

- `feat: 상품 삭제 요청과 응답 구현`

## 최종 검증 조건

- 각 SUB-TASK는 실패하는 테스트를 먼저 작성하고 해당 계층의 테스트를 통과한 뒤 커밋한다.
- 전체 API 정상·실패 흐름과 기존 Product API 회귀 테스트가 통과한다.
