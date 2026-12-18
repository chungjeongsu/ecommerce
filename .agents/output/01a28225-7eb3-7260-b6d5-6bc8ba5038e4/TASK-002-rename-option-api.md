# 옵션 이름 변경 API 구현 계획

## 작업 정보

- task_id: TASK-002
- depends_on: [TASK-001]
- 상태: 신규 제안

## 목적

기존 옵션의 표시 이름을 바꾼다.

## API

- 경로 또는 계약: `PATCH /products/{productId}/options/{optionId}`
- 입력: sellerId, productId, optionId, 새 이름
- 성공: 옵션명을 저장하고 변경된 이름을 반환한다. 주문 이력이 있어도 변경할 수 있다.
- 거부: 옵션이 다른 상품에 속하거나 1~10자 규칙을 어기거나 같은 상품의 옵션명과 대소문자 무시 중복이면 거부한다.

## 참고 문서

- D1: `.agents/infos/domain/product/aggregate-root.md`
- D2: `.agents/infos/domain/product/internal-object.md`
- D3: `.agents/infos/domain/product/usecase.md` — PRD-AGG-006, 013; PRD-OBJ-001, 010; PRD-UC-004~005, 023
- A1: `.agents/infos/architecture/convention/application/application.md`
- A2: `.agents/infos/architecture/convention/presentation/presentation.md`
- A3: `.agents/infos/architecture/convention/application/Command.md`
- A4: `.agents/infos/architecture/convention/application/Result.md`
- A5: `.agents/infos/architecture/convention/application/UseCase.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. 옵션 이름 변경 규칙과 단위 테스트

### 참고 문서

- D1, D2, T1

### 변경 대상

- `Product.changeOptionName`, `Option`, `ProductTest`

### 완료 조건

- 이미 있는 변경 행위를 재사용하고 소속·1~10자·대소문자 무시 중복·Variant가 있어도 이름 변경 허용을 검증한다. 빠진 규칙만 보완한다.

### Commit

- `feat: 옵션 이름 변경 규칙 검증`

## SUB-TASK-002. 옵션 이름 변경 유스케이스와 단위 테스트

### 참고 문서

- D3, A1, A3, A4, A5, T1

### 변경 대상

- `RenameOptionUseCase`, `RenameOptionUseCaseImpl`, `RenameOptionCommand`, `RenameOptionResult`, `RenameOptionUseCaseImplTest`

### 완료 조건

- 판매자 권한·소유권·Option 소속을 확인하고 변경을 저장한다. 과거 주문 스냅샷은 수정하지 않는다.

### Commit

- `feat: 옵션 이름 변경 유스케이스 구현`

## SUB-TASK-003. 옵션 이름 변경 HTTP 진입점과 테스트

### 참고 문서

- A2, T1

### 변경 대상

- `RenameOptionReq`, `RenameOptionRes`, `ProductController`, `ProductControllerTest`

### 완료 조건

- 경로와 본문을 Command로 변환하고 결과·입력 오류·소속 오류의 HTTP 응답을 검증한다.

### Commit

- `feat: 옵션 이름 변경 요청과 응답 구현`

## 최종 검증 조건

- 각 SUB-TASK는 실패하는 테스트를 먼저 작성하고 해당 계층의 테스트를 통과한 뒤 커밋한다.
- 전체 API 정상·실패 흐름과 기존 Product API 회귀 테스트가 통과한다.
