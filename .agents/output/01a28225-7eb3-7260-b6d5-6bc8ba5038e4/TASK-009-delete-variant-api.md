# Variant 삭제 요청 API 구현 계획

## 작업 정보

- task_id: TASK-009
- depends_on: [TASK-008]
- 상태: 신규 제안

## 목적

삭제 요청을 판매 중지로 처리해 주문 이력을 보존한다.

## API

- 경로 또는 계약: `DELETE /variants/{variantId}`
- 입력: sellerId, variantId
- 성공: 연결된 Inventory가 있으면 먼저 CLOSING 전환에 성공한 뒤 Variant를 STOPPED로 저장한다. Inventory가 없으면 Variant만 STOPPED로 저장한다.
- 거부: 소유자가 아니거나 Inventory 전환에 실패하면 Variant 상태를 바꾸지 않는다. 물리 삭제하지 않는다.

## 참고 문서

- D1: `.agents/infos/domain/product/aggregate-root.md`
- D2: `.agents/infos/domain/product/internal-object.md`
- D3: `.agents/infos/domain/product/usecase.md` — PRD-UC-010~014, 017~019, 021
- A1: `.agents/infos/architecture/convention/application/application.md`
- A2: `.agents/infos/architecture/convention/presentation/presentation.md`
- A3: `.agents/infos/architecture/convention/application/Command.md`
- A4: `.agents/infos/architecture/convention/application/Result.md`
- A5: `.agents/infos/architecture/convention/application/UseCase.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. 판매 단위 삭제 요청 유스케이스와 테스트

### 참고 문서

- D3, A1, A3, A4, A5, T1

### 변경 대상

- `DeleteVariantUseCase`, `DeleteVariantUseCaseImpl`, `DeleteVariantCommand`, `DeleteVariantResult`, `DeleteVariantUseCaseImplTest`

### 완료 조건

- 소유권을 확인한 뒤 TASK-008의 중지 조정 흐름을 재사용한다. Inventory가 있으면 CLOSING 성공을 확인하고 Variant를 중지하며, 한 단계라도 실패하면 전체를 롤백한다. Variant와 이력은 물리 삭제하지 않는다.

### Commit

- `feat: 상품 변형 삭제 요청 유스케이스 구현`

## SUB-TASK-002. 판매 단위 삭제 HTTP 진입점과 테스트

### 참고 문서

- A2, T1

### 변경 대상

- `DeleteVariantReq`, `DeleteVariantRes`, `ProductController`, `ProductControllerTest`

### 완료 조건

- 삭제 요청에서 Inventory CLOSING 후 Variant STOPPED 순서를 검증한다. Inventory가 없을 때의 성공과 권한·Inventory 실패 응답도 검증한다.

### Commit

- `feat: 상품 변형 삭제 요청과 응답 구현`

## 최종 검증 조건

- 각 SUB-TASK는 실패하는 테스트를 먼저 작성하고 해당 계층의 테스트를 통과한 뒤 커밋한다.
- 전체 API 정상·실패 흐름과 기존 Product API 회귀 테스트가 통과한다.
