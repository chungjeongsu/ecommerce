# Variant 가격 변경 API 구현 계획

## 사용자 요청

- Variant의 Price를 업데이트하는 API를 구현한다.
- HTTP API까지 구현한다.

## 확정된 계약

- HTTP 메서드와 경로: `PATCH /variants/{variantId}/price`
- 요청 본문: `sellerId`, `price`
- 성공 응답: `200 OK`, 변경된 `variantId`, `price`, `status`
- `price`는 0 이상이어야 한다.
- 활성 판매자만 요청할 수 있다.
- 상품 소유자만 해당 Variant의 가격을 변경할 수 있다.
- 존재하지 않는 Variant는 `404 Not Found`로 응답한다.
- 요청 형식 및 가격 불변식 오류는 `400 Bad Request`로 응답한다.

예시:

```json
{
  "sellerId": 1,
  "price": 12000
}
```

## 작업 범위

| ID | 작업명 | 선행 작업 |
|---|---|---|
| TASK-001 | Variant 가격 변경 도메인 테스트 보강 | 없음 |
| TASK-002 | Variant 가격 변경 UseCase·Repository | TASK-001 |
| TASK-003 | HTTP Request·Response·Controller 연결 | TASK-002 |
| TASK-004 | 단위·웹·Spring 통합 테스트 | TASK-001, TASK-002, TASK-003 |
| TASK-005 | 전체 테스트 및 빌드 검증 | TASK-004 |

## 구현 계획

### TASK-001. 도메인 가격 변경

- 기존 `Product.changeVariantPrice`와 `Variant.changePrice` 행위를 사용한다.
- 가격 변경 성공 및 음수 가격 거부를 도메인 테스트로 검증한다.
- 가격 변경 실패 시 기존 가격이 유지되는지 확인한다.

### TASK-002. Application·Persist

- `UpdateVariantPriceCommand`, `UpdateVariantPriceResult`, `UpdateVariantPriceUseCase`를 추가한다.
- Variant ID로 Product Aggregate를 조회하는 Repository 쿼리를 추가한다.
- 활성 판매자 확인 → Product 조회 → 소유권 확인 → Variant 가격 변경 → 저장 순서를 구현한다.
- `VARIANT_NOT_FOUND`, 잘못된 가격 변경 요청 오류를 Product 오류 계약에 추가한다.

### TASK-003. HTTP API

- `UpdateVariantPriceReq`, `UpdateVariantPriceRes`를 추가한다.
- `ProductController`에 `PATCH /variants/{variantId}/price`를 추가한다.
- Request의 `sellerId`와 `price`를 기본 검증하고 Command로 변환한다.
- Domain/Application 결과를 외부 응답 DTO로 변환한다.

### TASK-004. 테스트

- Variant 도메인 가격 변경 테스트
- UseCase의 정상 변경, 권한 실패, 상품 소유자 불일치, Variant 없음, 음수 가격 테스트
- Controller의 성공 응답과 요청 검증·오류 매핑 테스트
- MySQL Spring 통합 환경의 실제 가격 변경·404 테스트
- Variant ID 기반 Repository 조회 테스트

### TASK-005. 완료 검증

- Product 관련 테스트 전체 실행
- Gradle 전체 테스트 실행
- Gradle 빌드 실행
- 변경 파일과 테스트 결과 점검

## 제외 범위

- Variant 상태 변경
- 옵션 조합 변경
- 인증 필터·로그인 컨텍스트 구축
- 주문·재고 가격 스냅샷 로직 변경
- 기존 Flyway 스키마 변경

## 완료 조건

- [x] 도메인 불변식과 기존 Aggregate 행위를 통해 가격이 변경된다.
- [x] 활성 판매자와 상품 소유권을 검증한다.
- [x] 지정된 HTTP 경로에서 성공 응답을 반환한다.
- [x] 잘못된 요청과 존재하지 않는 Variant를 합의된 상태 코드로 반환한다.
- [x] 관련 단위·웹·통합 테스트가 통과한다.
- [x] 전체 빌드가 통과한다.

## 검증 결과

- `cleanTest test`: 25개 테스트 클래스, 174개 테스트, 실패 0건, 스킵 0건
- `build -x test`: 성공
- Sub-Agent 독립 검증: 1회 시도, 결과 반환 전 타임아웃으로 종료
