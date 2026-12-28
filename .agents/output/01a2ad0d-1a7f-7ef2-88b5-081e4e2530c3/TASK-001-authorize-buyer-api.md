# 구매자 권한 확인 공개 API 구현 계획

## 작업 정보

- task_id: TASK-001
- depends_on: []
- branch_name: v1/feat/payment-api-task-001
- worktree: .worktree/01a2ad0d-1a7f-7ef2-88b5-081e4e2530c3/task-001

## 목적

결제 모듈이 User 모듈에 “이 사용자가 결제할 수 있는 구매자인가?”를 물어보고, 가능 여부를 받을 수 있게 한다.

## 작업 범위

결제 생성·승인·재시도 기능에서 사용할 구매자 권한 확인 API를 만든다.
결제 모듈이 사용자 ID를 보내면 User 모듈이 `authorized=true` 또는 `false`를 돌려준다.

예를 들어 사용자 `10`이 정상 이용 중인 구매자라면 `true`, 
판매자이거나 탈퇴한 회원이라면 `false`다. 
이 기능의 코드 이름은 `AuthorizeBuyerApi.execute(AuthorizeBuyerReq(userId)) → AuthorizeBuyerRes(authorized)`다.

기존 판매자 권한 확인 기능은 그대로 사용한다. 
로그인과 Redis 세션 기능 전체를 구현하는 작업은 포함하지 않는다. 
이 API는 전달된 ID의 구매자 권한을 확인하며, 요청자가 로그인한 본인인지를 확인하는 인증 기능과는 구분한다.

## 참고 문서

- D9: `.agents/infos/domain/user/usecase.md`
- D10: `.agents/infos/domain/user/internal-object.md`
- A1: `.agents/infos/architecture/module/spring-modulith.md`
- A2: `.agents/infos/architecture/convention/api/Contract.md`
- A3: `.agents/infos/architecture/convention/application/application.md`
- T1: `.agents/infos/testing/test.md`

## 핵심 구현 및 검증 규칙

각 SubTask는 하나의 커밋으로 묶는다. 먼저 기대하는 동작을 테스트로 작성하고, 그 테스트를 통과하는 코드를 만든 뒤 읽기 쉽게 정리한다. 이를 테스트 주도 개발(TDD)이라고 한다. 이미 구현되어 수정할 필요가 없는 계층은 새로 만들지 않는다.

데이터를 주고받는 경계마다 필요한 값만 담은 전달용 객체(DTO)를 사용한다. 예를 들어 사용자에게 받은 HTTP 요청, 내부 기능에 전달할 Command, Toss에 보낼 요청은 서로 다른 타입으로 만든다. 사용자 객체 전체나 데이터베이스 조회 기능을 다른 모듈에 넘기는 대신, 필요한 값과 결과를 공개 API로 전달한다.

기존 JPA 도메인 모델은 재사용한다. 이번 작업 때문에 프로젝트 전체의 저장 구조를 다시 나누지는 않는다. 업무상 거부 사유는 기존 `BusinessException`과 모듈별 오류 코드로 표현한다. 예를 들어 없는 결제를 조회하면 결제 모듈의 오류 코드로 응답한다.

실행기가 부모 브랜치 `v1/feat/payment-api`에서 작업 브랜치를 준비한다. 먼저 끝나야 하는 Task는 `depends_on`에 적혀 있으며, 그 결과가 부모 브랜치에 반영된 다음 후속 Task를 시작한다.

각 Task는 관련 테스트와 `./gradlew build`를 통과해야 한다. 실제 저장·잠금·전체 취소 동작은 MySQL을 띄우는 Testcontainers로 확인한다. PG 연동은 실제 결제 대신 테스트용 HTTP 서버로 확인한다. 실행하지 못한 검증은 성공으로 기록하지 않는다. 저장 구조를 바꿔야 하면 기존 SQL 파일을 고치지 않고, 다음 미사용 버전의 Flyway 파일을 추가한다.

## SUB-TASK-001. API 계층: 구매자 권한 계약

### 참고 문서

D9, D10, A1, A2

### 변경 대상

- `src/main/java/com/ecommerce/project/user/api/AuthorizeBuyerApi.java`
- `src/main/java/com/ecommerce/project/user/api/request/AuthorizeBuyerReq.java`
- `src/main/java/com/ecommerce/project/user/api/response/AuthorizeBuyerRes.java`

### 자세한 설명

결제 모듈은 사용자 ID만 전달하고, User 모듈은 구매자 권한 확인 결과만 반환하도록 입력과 출력의 약속을 정한다. 이런 약속을 공개 API 계약이라고 한다.

예를 들어 `userId=10`을 전달했을 때의 결과는 다음과 같다.

| 사용자 상태 | 반환 결과 |
|---|---|
| 정상 이용 중인 구매자 | `authorized=true` |
| 판매자 | `authorized=false` |
| 탈퇴한 회원 | `authorized=false` |
| 존재하지 않는 사용자 | `authorized=false` |
| 사용자 ID를 전달하지 않는 등 잘못된 입력 | `authorized=false` |

User 모듈 안에서 역할과 상태를 나타내는 `UserRole`, `UserStatus`나 사용자 객체 `User` 전체를 반환하지 않는다. 
결제 모듈에는 `authorized` 값만 전달한다. 판정 방식은 기존 `authorizeSeller`에 맞추며, 근거 규칙은 USR-UC-029~031이다.

### Commit

- `feat: 구매자 권한 확인 공개 계약 정의`

## SUB-TASK-002. Application 계층: 구매자 권한 판단

### 참고 문서

D9, D10, A3, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/application/AuthorizeBuyerApiImpl.java`
- `src/test/java/com/ecommerce/project/user/internal/application/AuthorizeBuyerApiImplTest.java`

### 자세한 설명

User 모듈이 사용자 ID로 저장된 회원을 찾아 역할과 이용 상태를 확인한다. 
기존 조회 기능인 `UserRepository`를 사용하고, 정상 이용 중(`ACTIVE`)이면서 구매자(`BUYER`)일 때만 `true`를 반환한다.

예를 들어 구매자여도 이미 탈퇴했다면 `false`다. 
정상 구매자·판매자·탈퇴 회원·없는 회원·null 입력을 각각 테스트한다. 
기존 판매자 권한 확인 테스트도 실행해 이번 추가로 기존 기능이 바뀌지 않았는지 확인한다.

이미 있는 회원 속성과 조회 기능으로 처리할 수 있으므로 Domain과 Persist 계층은 수정하지 않는다.

### Commit

- `feat: 활성 구매자 권한 확인 구현`

## 최종 검증 조건

- 정상 이용 중인 구매자에게만 true를 반환하고, 판매자·탈퇴 회원·없는 회원·잘못된 입력에는 false를 반환한다.
- 결제 모듈에 전달하는 결과에는 authorized만 담고 User 객체와 내부 역할·상태 타입은 담지 않는다.
- 구매자 권한 확인 테스트와 기존 판매자 권한 확인 테스트가 통과한다.
