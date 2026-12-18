# 주문용 Product 공개 API 구현 계획

## 작업 정보

- task_id: TASK-013
- depends_on: [TASK-008, TASK-011]
- 상태: 신규 제안

## 목적

Order 등 다른 모듈에 현재 주문 가능한 Variant의 가격과 표시 정보를 제공한다.

## API

- 경로 또는 계약: `GetOrderableVariantApi (모듈 내부 공개 계약)`
- 입력: variantId
- 성공: Product가 ON_SALE이고 Variant가 ACTIVE이면 상품·옵션 이름과 현재 단가의 불변 스냅샷을 반환한다.
- 거부: 상품·Variant가 없거나 판매 중지 상태면 주문 가능 결과를 주지 않는다. 재고 수량·예약 가능 여부는 Inventory가 판단한다.

## 참고 문서

- D1: `.agents/infos/domain/product/aggregate-root.md`
- D2: `.agents/infos/domain/product/internal-object.md`
- D3: `.agents/infos/domain/product/usecase.md` — PRD-UC-006~009, 016, 019~021
- A1: `.agents/infos/architecture/convention/application/application.md`
- A2: `.agents/infos/architecture/convention/api/api.md`
- A3: `.agents/infos/architecture/convention/application/Command.md`
- A4: `.agents/infos/architecture/convention/application/Result.md`
- A5: `.agents/infos/architecture/convention/application/UseCase.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. 주문 가능 상태 판단과 단위 테스트

### 참고 문서

- D1, D2, T1

### 변경 대상

- `Product`, `Variant`, `ProductTest`

### 완료 조건

- Product가 ON_SALE이고 Variant가 ACTIVE일 때만 현재 조합을 주문 가능으로 판단한다.

### Commit

- `feat: 상품 주문 가능 상태 규칙 구현`

## SUB-TASK-002. 주문용 조회 유스케이스와 테스트

### 참고 문서

- D3, A1, A3, A4, A5, T1

### 변경 대상

- `GetOrderableVariantUseCase`, `GetOrderableVariantUseCaseImpl`, `GetOrderableVariantCommand`, `GetOrderableVariantResult`, `GetOrderableVariantUseCaseImplTest`

### 완료 조건

- 상품명·옵션 표시 정보·현재 단가를 불변 결과로 만들고 중지·없음 사례를 구분한다.

### Commit

- `feat: 주문용 상품 정보 조회 유스케이스 구현`

## SUB-TASK-003. Product 공개 계약과 테스트

### 참고 문서

- A2, T1

### 변경 대상

- `GetOrderableVariantApi`, `GetOrderableVariantReq`, `GetOrderableVariantRes`, `GetOrderableVariantApiImpl`, 계약 테스트

### 완료 조건

- Result를 공개 응답으로 변환하고 Entity를 노출하지 않는다. Modulith 모듈 경계와 계약을 검증한다.

### Commit

- `feat: 주문용 상품 정보 공개 계약 구현`

## 최종 검증 조건

- 각 SUB-TASK는 실패하는 테스트를 먼저 작성하고 해당 계층의 테스트를 통과한 뒤 커밋한다.
- 전체 API 정상·실패 흐름과 기존 Product API 회귀 테스트가 통과한다.
