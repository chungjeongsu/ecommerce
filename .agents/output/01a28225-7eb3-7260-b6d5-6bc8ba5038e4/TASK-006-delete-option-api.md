# 옵션 삭제 API 구현 계획

## 작업 정보

- task_id: TASK-006
- depends_on: [TASK-001]
- 상태: 신규 제안

## 목적

Variant가 없는 상품에서 Option과 그 OptionValue를 한 번에 제거한다.

## API

- 경로 또는 계약: `DELETE /products/{productId}/options/{optionId}`
- 입력: sellerId, productId, optionId
- 성공: Product에 Variant가 하나도 없으면 대상 Option과 그 값들을 같은 트랜잭션에서 삭제한다.
- 거부: ACTIVE·STOPPED와 관계없이 Variant가 하나라도 있거나 대상 Option이 다른 상품에 속하면 거부한다.

## 참고 문서

- D1: `.agents/infos/domain/product/aggregate-root.md`
- D2: `.agents/infos/domain/product/internal-object.md`
- D3: `.agents/infos/domain/product/usecase.md` — PRD-AGG-020; PRD-UC-004, 023
- A1: `.agents/infos/architecture/convention/application/application.md`
- A2: `.agents/infos/architecture/convention/presentation/presentation.md`
- A3: `.agents/infos/architecture/convention/application/Command.md`
- A4: `.agents/infos/architecture/convention/application/Result.md`
- A5: `.agents/infos/architecture/convention/application/UseCase.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. 옵션 삭제 불변식과 단위 테스트

### 참고 문서

- D1, D2, T1

### 변경 대상

- `Product`, `Option`, `ProductTest`

### 완료 조건

- Variant가 없을 때 Option과 그 값들을 함께 제거해 빈 Option을 남기지 않는다. Variant가 있으면 삭제를 거부하고 Product 상태를 유지한다.

### Commit

- `feat: 옵션 삭제 도메인 규칙 구현`

## SUB-TASK-002. 옵션 삭제 유스케이스와 단위 테스트

### 참고 문서

- D3, A1, A3, A4, A5, T1

### 변경 대상

- `DeleteOptionUseCase`, `DeleteOptionUseCaseImpl`, `DeleteOptionCommand`, `DeleteOptionResult`, `DeleteOptionUseCaseImplTest`

### 완료 조건

- 판매자 권한과 소유권을 확인한 뒤 Product Root에서 Variant가 없는지 확인하고 Option 삭제를 저장한다. 주문 이력 조회 API는 호출하지 않는다.

### Commit

- `feat: 옵션 삭제 유스케이스 구현`

## SUB-TASK-003. 옵션 삭제 HTTP 진입점과 테스트

### 참고 문서

- A2, T1

### 변경 대상

- `DeleteOptionReq`, `DeleteOptionRes`, `ProductController`, `ProductControllerTest`

### 완료 조건

- 정상 삭제와 Variant 존재·소유권 오류의 HTTP 응답을 검증한다.

### Commit

- `feat: 옵션 삭제 요청과 응답 구현`

## 최종 검증 조건

- 각 SUB-TASK는 실패하는 테스트를 먼저 작성하고 해당 계층의 테스트를 통과한 뒤 커밋한다.
- 전체 API 정상·실패 흐름과 기존 Product API 회귀 테스트가 통과한다.
