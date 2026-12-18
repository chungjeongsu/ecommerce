# Variant 중지 시 Inventory 연동 구현 계획

## 작업 정보

- task_id: TASK-008
- depends_on: [TASK-007]
- 상태: 기존 API의 미구현 규칙

## 목적

판매자가 Variant를 중지하면 그 Variant의 새 재고 예약도 막는다. Variant 상태만 바꾸면 연결된 Inventory는 계속 ACTIVE여서 예약을 받을 수 있으므로, 기존 상태 변경 API에 재고 마감 절차를 붙인다.

## API

- 경로 또는 계약: `PATCH /variants/{variantId}/status`
- 입력: sellerId, variantId, ACTIVE 또는 STOPPED
- 성공: STOPPED 요청이고 Inventory가 있으면 Inventory를 먼저 CLOSING으로 바꾼 뒤 Variant를 STOPPED로 바꾼다. Inventory가 없으면 Variant만 중지한다. ACTIVE 요청은 기존 상태 변경 흐름을 사용한다.
- 거부: Inventory를 CLOSING으로 바꾸지 못하면 Variant도 중지하지 않는다. 둘 중 어느 저장이 실패해도 두 상태 변경을 함께 롤백한다.

## 동작 예시

- 판매 중지 전: Variant ACTIVE, Inventory ACTIVE → 새 재고 예약 가능.
- 판매 중지 후: Variant STOPPED, Inventory CLOSING → 새 재고 예약 불가. 이미 잡힌 예약의 확정·해제는 가능.
- Inventory가 없는 Variant: Inventory 변경 없이 Variant만 STOPPED.

## 참고 문서

- D1: `.agents/infos/domain/product/aggregate-root.md`
- D2: `.agents/infos/domain/product/internal-object.md`
- D3: `.agents/infos/domain/product/usecase.md` — PRD-AGG-023~025; PRD-OBJ-008~009; PRD-UC-010~014, 021, 026, 030
- A1: `.agents/infos/architecture/convention/application/application.md`
- A2: `.agents/infos/architecture/convention/presentation/presentation.md`
- A3: `.agents/infos/architecture/convention/application/Command.md`
- A4: `.agents/infos/architecture/convention/application/Result.md`
- A5: `.agents/infos/architecture/convention/application/UseCase.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. 재고 마감 공개 계약과 테스트

### 참고 문서

- D3, A1, T1

### 변경 대상

- `inventory/api`의 마감 요청·결과 계약, Inventory API 구현과 계약 테스트

### 완료 조건

- variantId로 연결된 Inventory를 찾아, 있으면 CLOSING으로 바꾸는 공개 API를 제공한다. 없을 때와 전환 실패를 구분하며 기존 예약은 그대로 둔다.

### Commit

- `feat: 재고 마감 공개 계약 구현`

## SUB-TASK-002. 판매 단위 중지 조정과 테스트

### 참고 문서

- D3, A1, A3, A4, A5, T1

### 변경 대상

- `ChangeVariantStatusUseCaseFacade`, 기존 `ChangeVariantStatusUseCaseImpl`, `ChangeVariantStatusUseCaseFacadeTest`

### 완료 조건

- 기존 Command·Result를 재사용한다. 판매자 권한과 소유권 확인 후 STOPPED 요청이면 Inventory 공개 API를 먼저 호출하고, 성공하면 Variant를 중지한다. 두 상태 변경은 같은 트랜잭션에서 처리한다.

### Commit

- `feat: 상품 변형 중지와 재고 마감 연동`

## SUB-TASK-003. 기존 HTTP 흐름의 통합 테스트

### 참고 문서

- A2, T1

### 변경 대상

- 기존 `ProductController`, `ChangeVariantStatusReq`, `ChangeVariantStatusRes`, `ChangeVariantStatusApiIntegrationTest`

### 완료 조건

- 기존 경로를 통해 Inventory 없음·성공·실패와 실제 DB 롤백, 예약 확정·해제를 검증한다.

### Commit

- `feat: 상품 변형 중지 연동 검증`

## 최종 검증 조건

- 각 SUB-TASK는 실패하는 테스트를 먼저 작성하고 해당 계층의 테스트를 통과한 뒤 커밋한다.
- 전체 API 정상·실패 흐름과 기존 Product API 회귀 테스트가 통과한다.
