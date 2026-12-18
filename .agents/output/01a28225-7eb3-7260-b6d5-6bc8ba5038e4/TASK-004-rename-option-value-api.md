# 옵션값 이름 변경 API 구현 계획

## 작업 정보

- task_id: TASK-004
- depends_on: [TASK-003]
- 상태: 신규 제안

## 목적

기존 옵션값의 표시 이름을 바꾼다.

## API

- 경로 또는 계약: `PATCH /products/{productId}/options/{optionId}/values/{valueId}`
- 입력: sellerId, productId, optionId, valueId, 새 이름
- 성공: 어떤 Variant에서도 사용하지 않는 옵션값의 이름을 저장하고 변경된 값을 반환한다. 과거 주문 스냅샷은 그대로 둔다.
- 거부: ACTIVE·STOPPED와 관계없이 Variant가 해당 옵션값을 사용 중이면 거부한다. 소속이 다르거나 이름 길이·대소문자 무시 중복 규칙을 어겨도 거부한다.

## 참고 문서

- D1: `.agents/infos/domain/product/aggregate-root.md`
- D2: `.agents/infos/domain/product/internal-object.md`
- D3: `.agents/infos/domain/product/usecase.md` — PRD-OBJ-003, 011, 013; PRD-UC-004~005, 023
- A1: `.agents/infos/architecture/convention/application/application.md`
- A2: `.agents/infos/architecture/convention/presentation/presentation.md`
- A3: `.agents/infos/architecture/convention/application/Command.md`
- A4: `.agents/infos/architecture/convention/application/Result.md`
- A5: `.agents/infos/architecture/convention/application/UseCase.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. 옵션값 이름 변경 규칙과 단위 테스트

### 참고 문서

- D1, D2, T1

### 변경 대상

- `Product.changeOptionValueName`, `OptionValue`, `ProductTest`

### 완료 조건

- 값의 소속·1~10자·대소문자 무시 중복을 검증한다. Variant에서 사용 중이면 ACTIVE·STOPPED 모두 이름 변경을 거부하고 실패 후 기존 이름을 유지한다. 사용하지 않는 값은 변경할 수 있다.

### Commit

- `feat: 옵션값 이름 변경 규칙 검증`

## SUB-TASK-002. 옵션값 이름 변경 유스케이스와 단위 테스트

### 참고 문서

- D3, A1, A3, A4, A5, T1

### 변경 대상

- `RenameOptionValueUseCase`, `RenameOptionValueUseCaseImpl`, `RenameOptionValueCommand`, `RenameOptionValueResult`, `RenameOptionValueUseCaseImplTest`

### 완료 조건

- 판매자 권한과 Product·Option·OptionValue 소속을 확인하고 Root 행위로 이름을 변경해 저장한다. Variant 사용 중이면 저장하지 않으며 과거 주문 스냅샷은 변경하지 않는다.

### Commit

- `feat: 옵션값 이름 변경 유스케이스 구현`

## SUB-TASK-003. 옵션값 이름 변경 HTTP 진입점과 테스트

### 참고 문서

- A2, T1

### 변경 대상

- `RenameOptionValueReq`, `RenameOptionValueRes`, `ProductController`, `ProductControllerTest`

### 완료 조건

- 경로·본문 입력, Command 변환, 정상·중복·소속·Variant 사용 중 오류 응답을 검증한다.

### Commit

- `feat: 옵션값 이름 변경 요청과 응답 구현`

## 최종 검증 조건

- 각 SUB-TASK는 실패하는 테스트를 먼저 작성하고 해당 계층의 테스트를 통과한 뒤 커밋한다.
- 전체 API 정상·실패 흐름과 기존 Product API 회귀 테스트가 통과한다.
