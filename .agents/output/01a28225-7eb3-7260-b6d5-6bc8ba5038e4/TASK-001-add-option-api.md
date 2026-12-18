# 옵션 추가 API 구현 계획

## 작업 정보

- task_id: TASK-001
- depends_on: []
- 상태: 신규 제안

## 목적

상품에 색상 같은 옵션과 첫 옵션값들을 함께 만든다.
새 옵션은 첫 Variant를 만들기 전에 모두 구성한다.

## API

- 경로 또는 계약: `POST /products/{productId}/options`
- 입력: sellerId, productId, 옵션명, 하나 이상의 옵션값 이름
- 성공: Option과 모든 OptionValue를 저장하고 생성된 식별자와 이름을 반환한다.
- 거부: Variant가 하나라도 존재하면 상태가 ACTIVE든 STOPPED든 새 Option을 추가할 수 없다. 옵션명이 중복되거나 값이 없거나 이름 길이·중복 규칙을 어겨도 거부하며, 일부만 저장하지 않는다.

## 참고 문서

- D1: `.agents/infos/domain/product/aggregate-root.md`
- D2: `.agents/infos/domain/product/internal-object.md`
- D3: `.agents/infos/domain/product/usecase.md` — PRD-AGG-006~008, 012; PRD-OBJ-001~004, 013; PRD-UC-004, 023
- A1: `.agents/infos/architecture/convention/application/application.md`
- A2: `.agents/infos/architecture/convention/presentation/presentation.md`
- A3: `.agents/infos/architecture/convention/application/Command.md`
- A4: `.agents/infos/architecture/convention/application/Result.md`
- A5: `.agents/infos/architecture/convention/application/UseCase.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. 옵션 생성 불변식과 단위 테스트

### 참고 문서

- D1, D2, T1

### 변경 대상

- `Product.addOption`, `Option`, `OptionValue`, `ProductTest`, `OptionTest`

### 완료 조건

- 옵션값 최소 1개, 이름 중복, Variant 존재 시 추가 금지와 생성 도중 오류가 나도 옵션이 남지 않는 원자성을 검증한다.

### Commit

- `feat: 옵션 생성 도메인 규칙 보완`

## SUB-TASK-002. 옵션 추가 유스케이스와 단위 테스트

### 참고 문서

- D3, A1, A3, A4, A5, T1

### 변경 대상

- `AddOptionUseCase`, `AddOptionUseCaseImpl`, `AddOptionCommand`, `AddOptionResult`, `AddOptionUseCaseImplTest`

### 완료 조건

- 판매자 권한·소유권을 확인하고 Product의 행위로 추가한 뒤 저장한다. 실패 시 저장하지 않고 생성된 ID를 Result로 반환한다.

### Commit

- `feat: 옵션 추가 유스케이스 구현`

## SUB-TASK-003. 옵션 추가 HTTP 진입점과 테스트

### 참고 문서

- A2, T1

### 변경 대상

- `AddOptionReq`, `AddOptionRes`, `ProductController`, `ProductControllerTest`, `AddOptionApiIntegrationTest`

### 완료 조건

- 요청 검증, Command 변환, Result 응답 변환과 성공·거부 HTTP 상태를 검증한다.

### Commit

- `feat: 옵션 추가 요청과 응답 구현`

## 최종 검증 조건

- 각 SUB-TASK는 실패하는 테스트를 먼저 작성하고 해당 계층의 테스트를 통과한 뒤 커밋한다.
- 전체 API 정상·실패 흐름과 기존 Product API 회귀 테스트가 통과한다.
