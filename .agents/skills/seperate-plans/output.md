## 위치 및 파일명

.agents/output/{요구사항 요약(영어로)}/{yyyy-mm-dd hh:mm:ss}-{skill명}.md

## 예시

**한국어로 작성한다!**

```markdown
# 상품 수정 API 구현 계획

## 작업 범위 산출물

- .agents/output/update-product/{파일명}-brainstorming.md

## 작업 목록

| ID | 작업명 | 선행 작업 |
|---|---|---|
| TASK-001 | 상품 정보 변경 도메인 구현 | 없음 |
| TASK-002 | 상품 수정 Repository 구현 | TASK-001 |
| TASK-003 | 상품 수정 UseCase 구현 | TASK-001, TASK-002 |
| TASK-004 | 상품 수정 HTTP API 구현 | TASK-003 |
| TASK-005 | 상품 수정 API 통합 테스트 | TASK-004 |

## TASK-001. 상품 정보 변경 도메인 구현

### 목적

- Product Aggregate의 상품명과 상품 설명을 변경할 수 있도록 한다.

### 변경 파일

| 파일 | 변경 유형 | 변경 내용 |
|---|---|---|
| Product.java | 수정 | 상품 정보 변경 행위 추가 |
| ProductTest.java | 수정 | 상품 정보 변경 단위 테스트 추가 |

### 참고 문서

- .agents/infos/domain/product/aggregate-root.md
- .agents/infos/architecture/convention/domain/domain.md
- .agents/infos/testing/test.md

### 구현 계획

- Product Aggregate에 상품 정보 변경 행위를 추가한다.
- 상품명과 상품 설명의 유효성을 검증한 후 변경한다.
- 전달되지 않은 필드는 기존 값을 유지한다.
- 모든 유효성 검증이 완료된 이후 상태를 변경한다.

### 주요 의사결정 및 근거

- 상품명과 설명의 변경 행위를 하나의 메서드로 구성한다.
  - 일부 속성만 변경되는 상황을 방지하고 원자성을 보장하기 위함이다.
- 유효성 검증은 Product Aggregate에서 수행한다.
  - 도메인 불변식을 Aggregate 내부에서 보장하기 위함이다.

### 인터페이스

- Product.changeInformation(...)
- 후속 TASK-003에서 해당 메서드를 사용한다.

### 테스트 계획

| 검증 대상 | 시나리오 | 기대 결과 |
|---|---|---|
| 상품명 변경 | 유효한 상품명 전달 | 상품명 변경 |
| 상품명 검증 | 허용 길이를 벗어난 상품명 전달 | 예외 발생 |
| 상품 설명 변경 | 유효한 설명 전달 | 상품 설명 변경 |
| 부분 수정 | 상품명만 전달 | 기존 설명 유지 |
| 원자성 | 유효한 상품명과 유효하지 않은 설명 전달 | 기존 상태 유지 |

### 완료 조건

- 상품명 및 상품 설명 변경 기능 구현
- 기존 Product 도메인 불변식 보존
- 상품 정보 변경 단위 테스트 통과

### Commit

- feat: 상품 정보 변경 도메인 구현

## TASK-002. 상품 수정 Repository 구현

...

## TASK-003. 상품 수정 UseCase 구현

...

## TASK-004. 상품 수정 HTTP API 구현

...

## TASK-005. 상품 수정 API 통합 테스트

...
```