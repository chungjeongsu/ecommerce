# 옵션값 추가 API 구현 계획

## 작업 정보

- task_id: TASK-003
- depends_on: [TASK-001]
- 상태: 신규 제안

## 목적

색상 옵션에 새 색상처럼 값을 하나 더한다.

## API

- 경로 또는 계약: `POST /products/{productId}/options/{optionId}/values`
- 입력: sellerId, productId, optionId, 옵션값 이름
- 성공: 기존 Option에 OptionValue를 저장하고 새 식별자와 이름을 반환한다. 기존 Variant는 바꾸지 않는다.
- 거부: 옵션이 다른 상품에 속하거나 값 이름이 1~10자를 벗어나거나 같은 옵션 안에서 대소문자 무시 중복이면 거부한다.

## 참고 문서

- D1: `.agents/infos/domain/product/aggregate-root.md`
- D2: `.agents/infos/domain/product/internal-object.md`
- D3: `.agents/infos/domain/product/usecase.md` — PRD-AGG-017; PRD-OBJ-003~004, 013; PRD-UC-004, 023
- A1: `.agents/infos/architecture/convention/application/application.md`
- A2: `.agents/infos/architecture/convention/presentation/presentation.md`
- A3: `.agents/infos/architecture/convention/application/Command.md`
- A4: `.agents/infos/architecture/convention/application/Result.md`
- A5: `.agents/infos/architecture/convention/application/UseCase.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. 옵션값 추가 규칙과 단위 테스트

### 참고 문서

- D1, D2, T1

### 변경 대상

- `Product.addOptionValue`, `Option`, `OptionValue`, `ProductTest`

### 완료 조건

- 기존 Option에만 값을 추가하고 대소문자 무시 중복을 거부한다. Variant가 있어도 값 추가는 가능하며 기존 Variant의 조합은 유지됨을 검증한다.

### Commit

- `feat: 옵션값 추가 도메인 규칙 검증`

## SUB-TASK-002. 옵션값 추가 유스케이스와 단위 테스트

### 참고 문서

- D3, A1, A3, A4, A5, T1

### 변경 대상

- `AddOptionValueUseCase`, `AddOptionValueUseCaseImpl`, `AddOptionValueCommand`, `AddOptionValueResult`, `AddOptionValueUseCaseImplTest`

### 완료 조건

- 판매자·Product·Option 소속을 확인하고 새 값을 저장해 ID를 반환한다.

### Commit

- `feat: 옵션값 추가 유스케이스 구현`

## SUB-TASK-003. 옵션값 추가 HTTP 진입점과 테스트

### 참고 문서

- A2, T1

### 변경 대상

- `AddOptionValueReq`, `AddOptionValueRes`, `ProductController`, `ProductControllerTest`

### 완료 조건

- 요청 검증과 Command·Result 변환, 정상·중복·소속 오류 응답을 검증한다.

### Commit

- `feat: 옵션값 추가 요청과 응답 구현`

## 최종 검증 조건

- 각 SUB-TASK는 실패하는 테스트를 먼저 작성하고 해당 계층의 테스트를 통과한 뒤 커밋한다.
- 전체 API 정상·실패 흐름과 기존 Product API 회귀 테스트가 통과한다.
