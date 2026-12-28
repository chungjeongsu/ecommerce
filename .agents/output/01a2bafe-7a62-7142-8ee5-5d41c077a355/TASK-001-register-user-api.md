# 회원가입 API 구현 계획

## 작업 정보

- task_id: TASK-001
- depends_on: []
- branch_name: main-task-001
- worktree: .worktree/01a2bafe-7a62-7142-8ee5-5d41c077a355/task-001

## 목적

구매자 또는 판매자 계정을 생성하고 비밀번호 원문 대신 BCrypt 해시만 저장한다.

## 작업 범위

- 입력: `name`, `email`, `password`, `role(BUYER|SELLER)`.
- 성공: HTTP 201, `userId`, `name`, `email`, `role`, `status` 반환. 자동 로그인은 하지 않는다.
- 적용 규칙: USR-AGG-001~005, USR-OBJ-001~003, USR-UC-016~022.
- 중복은 HTTP 409, 입력 오류는 HTTP 400. 기존 V4의 이메일·역할 고유 제약을 재사용한다.
- 설계 제안: USR-UC-018의 문구에 따라 탈퇴 이력이 있는 이메일은 역할과 무관하게 신규 가입을 거부한다. 활성 계정끼리는 같은 이메일로 역할별 가입이 가능하다.

## 공통 구현 기준

- 이 계획은 승인 전 초안이다. 구현·Git 작업·승인 DB 변경은 수행하지 않는다.
- Task는 API별 PR, Sub-Task는 계층 책임별 Commit 단위다. 각 계층 Commit 안에서 실패 테스트 → 구현 → 리팩터링 순서로 진행한다.
- 전체 정책·의존성·기존 JPA 모델 유지 제안은 같은 디렉터리의 `README.md`를 함께 검토한다.
- 변경 대상은 저장소 상대 경로이며, 기존 구현이 충분한 경우 중복 코드·의미 없는 커밋을 만들지 않는다.

## 참고 문서

- D1: `.agents/infos/domain/user/aggregate-root.md`
- D2: `.agents/infos/domain/user/internal-object.md`
- D3: `.agents/infos/domain/user/usecase.md`
- A3: `.agents/infos/architecture/convention/domain/domain.md`
- A4: `.agents/infos/architecture/convention/persist/Repository.md`
- A5: `.agents/infos/architecture/convention/application/application.md`
- A6: `.agents/infos/architecture/convention/application/UseCaseImpl.md`
- A7: `.agents/infos/architecture/convention/presentation/presentation.md`
- A9: `.agents/infos/architecture/convention/config/Configuration.md`
- A11: `.agents/infos/architecture/exception.md`
- A12: `.agents/infos/architecture/tool/flyway.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. Domain — 기존 사용자 생성 규칙 재사용

### 참고 문서

D1, D2, A3, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/domain/User.java`
- `src/test/java/com/ecommerce/project/user/internal/domain/UserTest.java`

### 자세한 설명

기존 `User.of()`와 BUYER/SELLER, ACTIVE 초기 상태를 재사용한다. 
이름 2~6자, 이메일 기본 형식, BCrypt 해시만 허용하는 기존 테스트를 먼저 확인한다. 
생성 실패 시 상태가 생기지 않는 경계 사례만 필요한 만큼 보완한다. 
이미 통과하는 테스트나 팩토리를 중복 작성하지 않는다.
원문 비밀번호 길이와 BCrypt 처리는 Application·Config가 맡는다. 
기존 이름의 앞뒤 공백 제거 동작을 유지하며 이메일은 변환하지 않는다.

### Commit

- `test: 회원가입 도메인 경계 조건 검증`

## SUB-TASK-002. Persist — 이메일 중복·탈퇴 이력 조회와 동시 가입 검증

### 참고 문서

D3, A4, A12, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/persist/UserRepository.java`
- `src/test/java/com/ecommerce/project/user/internal/persist/UserRepositoryTest.java`

### 자세한 설명

기존 `existsByEmailAndRole()`에 더해 이메일의 탈퇴 이력 조회와 이메일 기준 변경용 잠금 조회를 제공한다. 
가입과 TASK-007 탈퇴는 같은 이메일의 기존 행을 동일 순서로 잠그는 규약을 공유해 가입·탈퇴 경합을 직렬화한다. 
동일 역할의 동시 가입은 DB 고유 제약으로 최종 방어한다. 
실제 MySQL에서 같은 이메일·다른 역할 허용, 같은 역할 중복 거부, 대소문자 구분, 탈퇴 이메일 차단, 경합을 검증한다.
기존 V4를 수정하지 않으며 스키마 변경이 필요해지면 새 Flyway 버전을 사용한다. 
무관한 무결성 위반을 이메일 중복으로 변환하지 않는다.

### Commit

- `feat: 회원가입 중복 및 탈퇴 이메일 조회 구현`

## SUB-TASK-003. Config — BCrypt 구성

### 참고 문서

D3, A9, T1

### 변경 대상

- `build.gradle`
- `src/main/java/com/ecommerce/project/user/internal/config/PasswordConfig.java`
- `src/test/java/com/ecommerce/project/user/internal/config/PasswordConfigTest.java`

### 자세한 설명

Spring Security의 BCrypt 구현에 필요한 최소 의존성과 PasswordEncoder Bean을 추가한다. 
프로젝트에서 해시 알고리즘을 직접 구현하지 않는다. 
같은 원문도 서로 다른 솔트로 저장되고 `matches()`로 검증되는 동작을 확인한다. 
새 비밀번호는 문서대로 7~8자이며, 요청·Command를 포함해 원문과 해시를 로그나 응답에 노출하지 않는다.

### Commit

- `feat: 사용자 BCrypt 비밀번호 인코더 구성`

## SUB-TASK-004. Application — 회원가입 계약·트랜잭션·오류 구현

### 참고 문서

D1, D3, A5, A6, A11, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/application/usecase/RegisterUserUseCase.java`
- `src/main/java/com/ecommerce/project/user/internal/application/command/RegisterUserCommand.java`
- `src/main/java/com/ecommerce/project/user/internal/application/result/RegisterUserResult.java`
- `src/main/java/com/ecommerce/project/user/internal/application/RegisterUserUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/user/internal/exception/UserErrorCode.java`
- `src/test/java/com/ecommerce/project/user/internal/application/RegisterUserUseCaseImplTest.java`

### 자세한 설명

Command → UseCaseImpl → Result 흐름으로 입력 검증, 이메일 잠금·중복/탈퇴 확인, BCrypt 인코딩, User 생성, 저장, 결과 변환을 한 곳에서 조정한다. 
Command에도 Bean Validation과 실제 메서드 검증을 적용한다. 
가입 트랜잭션을 Impl이 소유한다. 
동시 저장의 `uk_users_email_role` 위반을 특정해 409로 변환한다. 
이름/이메일/역할은 도메인 규칙에 위임하며 비밀번호 6·7·8·9자 경계, 활성 역할별 가입, 탈퇴 이메일 거부, 저장 실패를 검증한다.

### Commit

- `feat: 회원가입 유스케이스 구현`

## SUB-TASK-005. Presentation — 회원가입 HTTP API와 통합 테스트

### 참고 문서

D3, A7, A11, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/presentation/controller/UserController.java`
- `src/main/java/com/ecommerce/project/user/internal/presentation/request/RegisterUserReq.java`
- `src/main/java/com/ecommerce/project/user/internal/presentation/response/RegisterUserRes.java`
- `src/test/java/com/ecommerce/project/user/RegisterUserApiIntegrationTest.java`

### 자세한 설명

POST /users 요청을 Command로 변환하고 Result를 HTTP 201 응답으로 변환한다. 
기본 이메일 검증은 도메인의 `local-part@domain` 기준과 일치시키며 과도한 이메일 정규화·제약을 추가하지 않는다. 
필수 값 누락·잘못된 역할·비밀번호 길이는 400, 중복/탈퇴 이메일은 409로 검증한다. 
JSON 응답에 password/passwordHash가 없는지 확인하고 성공·오류 계약을 통합 테스트로 검증한다.

### Commit

- `feat: 회원가입 HTTP API 및 통합 테스트 구현`

## 최종 검증 조건

- [ ] 구매자·판매자 가입 결과가 ACTIVE이며 원문은 저장·응답·로그에 노출되지 않는다.
- [ ] 같은 이메일의 역할별 활성 가입은 허용하고 중복 역할·탈퇴 이메일 재가입은 거부한다.
- [ ] MySQL 기반 대소문자 구분·고유 제약·동시 가입 검증과 계층별 테스트가 통과한다.
- [ ] 관련 단위·기술 연동·HTTP/계약 테스트 및 `./gradlew test build`가 통과한다. Docker/MySQL 미제공 등 실행 불가 조건은 실행기 결과로 보고하고 통과로 간주하지 않는다.
- [ ] 승인 후 Workspace → Implementation → Review → Publish 실행기의 검증으로 완료 여부를 확인한다.
