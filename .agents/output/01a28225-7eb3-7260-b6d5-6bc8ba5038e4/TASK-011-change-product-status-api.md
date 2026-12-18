# 상품 판매 상태 변경 API 구현 계획

## 작업 정보

- task_id: TASK-011
- depends_on: [TASK-007, TASK-008]
- 상태: 신규 제안

## 목적

상품 전체의 판매를 중지하거나 재개한다.

## API

- 경로 또는 계약: `PATCH /products/{productId}/status`
- 입력: sellerId, productId, ON_SALE 또는 STOPPED
- 성공: 상태를 저장해 반환한다. 재개는 ACTIVE Variant가 하나 이상이고 Product 규칙이 모두 맞을 때만 가능하다.
- 거부: 같은 상태로 전환하거나 재개 조건이 부족하면 거부한다. 재고 수량은 재개 조건이 아니다.

## 참고 문서

- D1: `.agents/infos/domain/product/aggregate-root.md`
- D2: `.agents/infos/domain/product/internal-object.md`
- D3: `.agents/infos/domain/product/usecase.md` — PRD-AGG-026; PRD-OBJ-014~015; PRD-UC-010, 020~021, 027, 031~032
- A1: `.agents/infos/architecture/convention/application/application.md`
- A2: `.agents/infos/architecture/convention/presentation/presentation.md`
- A3: `.agents/infos/architecture/convention/application/Command.md`
- A4: `.agents/infos/architecture/convention/application/Result.md`
- A5: `.agents/infos/architecture/convention/application/UseCase.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. 상품 판매 상태 불변식과 단위 테스트

### 참고 문서

- D1, D2, T1

### 변경 대상

- `Product.changeStatus`, `ProductTest`

### 완료 조건

- ON_SALE 재개는 ACTIVE Variant와 모든 Option 불변식을 필요로 한다. 중지는 기존 예약을 변경하지 않는다.

### Commit

- `feat: 상품 판매 상태 규칙 검증`

## SUB-TASK-002. 판매 상태 변경·재개 유스케이스와 테스트

### 참고 문서

- D3, A1, A3, A4, A5, T1

### 변경 대상

- `ChangeProductStatusUseCase`·`ResumeProductUseCase`와 각 Impl·Command·Result·단위 테스트

### 완료 조건

- 소유권을 확인하고 STOPPED 전이 또는 재개 조건을 검증한 뒤 상태를 저장한다. 재고 수량은 재개 조건이 아니다.

### Commit

- `feat: 상품 판매 상태 변경 유스케이스 구현`

## SUB-TASK-003. 판매 상태 변경 HTTP 진입점과 테스트

### 참고 문서

- A2, T1

### 변경 대상

- `ChangeProductStatusReq`, `ChangeProductStatusRes`, `ProductController`, `ProductControllerTest`

### 완료 조건

- 정상 전이, ACTIVE Variant 부재, 같은 상태 요청, 소유권 오류 응답을 검증한다.

### Commit

- `feat: 상품 판매 상태 변경 요청과 응답 구현`

## 최종 검증 조건

- 각 SUB-TASK는 실패하는 테스트를 먼저 작성하고 해당 계층의 테스트를 통과한 뒤 커밋한다.
- 전체 API 정상·실패 흐름과 기존 Product API 회귀 테스트가 통과한다.
