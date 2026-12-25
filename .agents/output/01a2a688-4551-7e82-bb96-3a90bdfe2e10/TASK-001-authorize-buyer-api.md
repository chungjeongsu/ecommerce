# 구매자 권한 확인 API 구현 계획

## 작업 정보

- task_id: TASK-001
- depends_on: []
- branch_name: v1/feat/order-api-task-001
- worktree: .worktree/01a2a688-4551-7e82-bb96-3a90bdfe2e10/task-001

## 목적

주문 생성·취소에서 사용할 활성 구매자 권한 확인 API를 제공한다.

## 작업 범위

UserApi.authorizeBuyer 하나를 추가한다. 기존 판매자 권한 조회 계약을 유지하고 로그인·세션 구현은 포함하지 않는다.

## 참고 문서

- D: `.agents/infos/domain/user/aggregate-root.md`, `.agents/infos/domain/user/usecase.md` (USR-UC-029~031)
- A: `.agents/infos/architecture/convention/api/api.md`, `.agents/infos/architecture/convention/api/Contract.md`, `.agents/infos/architecture/convention/api/Request.md`, `.agents/infos/architecture/convention/api/Response.md`, `.agents/infos/architecture/convention/application/ApiImpl.md`
- T: `.agents/infos/testing/test.md`
- BASE: `MAIN/user/api/UserApi.java`, `MAIN/user/internal/application/UserApiImpl.java`

## SUB-TASK-001. API 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/user/api/UserApi.java`
- `src/main/java/com/ecommerce/project/user/api/request/AuthorizeBuyerReq.java`
- `src/main/java/com/ecommerce/project/user/api/response/AuthorizeBuyerRes.java`

### 자세한 설명

입력 userId, 반환 authorized를 공개 모델로 정의한다. 
ACTIVE BUYER만 허용하며 null 요청/ID, 미존재·탈퇴·판매자는 false라는 계약을 명시한다. 
기존 authorizeSeller 계약을 유지한다. 
Entity와 계정 정보를 반환하지 않는다.

### Commit

- `feat: 구매자 권한 확인 공개 계약 추가`

## SUB-TASK-002. Application 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/application/UserApiImpl.java`
- `src/test/java/com/ecommerce/project/user/internal/application/UserApiImplTest.java`
- `src/test/java/com/ecommerce/project/user/AuthorizeBuyerApiIntegrationTest.java`

### 자세한 설명

기존 `authorizeSeller`를 유지하고 `authorizeBuyer`를 추가한다. 
입력은 userId, 반환은 authorized이다. 
ACTIVE이고 BUYER인 경우에만 true이며, 없는 사용자·WITHDRAWN·SELLER·null 요청/ID는 false로 기존 계약 스타일을 유지한다. 
내부 User 객체나 계정 정보를 반환하지 않는다. 기존 판매자 권한 동작도 회귀 검증한다.

실제 UserRepository에 생성한 활성 구매자·판매자·탈퇴 구매자로 공개 API를 호출한다. 
존재하지 않는 ID를 포함하여 권한 결과를 검증한다. 
사용자 가입·로그인 API를 새로 만들지 않는다.

기존 UserRepository와 User의 역할·상태를 사용한다. 
해당 계층 단위 테스트와 실제 저장소를 사용하는 API 통합 테스트를 이 Sub-Task에 포함한다.

### Commit

- `feat: 구매자 권한 확인 구현과 검증`

## 최종 검증 조건

- 활성 구매자만 true이며 기존 판매자 권한 동작을 유지한다.
- 단위·통합 테스트가 통과하고 계정 내부 정보가 공개되지 않는다.

## 공통 구현·검증 규칙

- 참조 경로와 변경 경로는 저장소 기준 상대 경로이다. 아래 Java 경로의 접두사 `MAIN`은 `src/main/java/com/ecommerce/project`, `TEST`는 `src/test/java/com/ecommerce/project`이다.
- D 문서의 규칙을 코드보다 우선 확인한다. Application은 Command → UseCase → Result, Presentation은 Request → Command 및 Result → Response 변환을 담당한다.
- 다른 모듈은 `api` 계약만 참조한다. 공개 DTO에 Entity·Repository·다른 모듈의 내부 enum을 노출하지 않는다.
- TDD로 실패하는 의미 있는 테스트부터 작성한다. 한국어 `@DisplayName`, given/when/then을 사용한다. 기존 도메인 객체·테스트를 재사용하고 광범위한 계층 재설계는 하지 않는다.
- MySQL 8.4 Testcontainers와 Flyway로 실제 잠금·커밋·롤백을 검증한다. H2 결과만으로 MySQL 동시성을 통과 처리하지 않는다.
- 각 Task에서 관련 테스트를 실행하고 `./gradlew build`를 검증한다. Java 21·Docker·의존성 다운로드 등 환경 문제로 실행하지 못하면 정확한 실패 사유를 보고하고 완료로 간주하지 않는다.
- 적용된 Flyway 파일 V1~V7을 수정하지 않는다. 필요성이 확인된 스키마 변경만 다음 미사용 버전으로 추가한다. 기존 주문/결제 조회 인덱스를 먼저 활용한다.
- 현재 작업 트리의 `gradlew`, `gradle/wrapper/gradle-wrapper.properties` 및 다른 세션 산출물 변경을 덮어쓰거나 이번 작업의 변경으로 포함하지 않는다.
- Task는 PR 단위, SUB-TASK는 커밋 단위이다. PR 대상은 `v1/feat/order-api`이며 `main` 대상 PR은 사람이 진행한다.
- 한 Task는 하나의 API/실행 진입점에 대한 PR이다. Sub-Task는 실제 변경이 필요한 계층별 커밋이며, 각 계층 테스트를 해당 Sub-Task에 함께 작성한다. 별도 테스트 전용 Sub-Task를 만들지 않는다. 기존 계층에 변경이 필요하지 않으면 형식적인 Sub-Task를 추가하지 않는다.
- Config는 필요한 경우 독립 Sub-Task로 분리한다. 공개 모듈 API의 계약은 API 계층, HTTP Controller와 Scheduler는 Presentation 계층으로 구분한다.

