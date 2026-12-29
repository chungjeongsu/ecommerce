# 비밀번호 변경 API 구현 계획

## 작업 정보

- task_id: TASK-006
- depends_on: [TASK-005]
- branch_name: main-task-006
- worktree: .worktree/01a2bafe-7a62-7142-8ee5-5d41c077a355/task-006

## 목적

현재 비밀번호로 본인 인증한 사용자만 새 BCrypt 해시로 비밀번호를 변경한다.

## 작업 범위

- 입력: 세션 Cookie, `currentPassword`, `newPassword`. 새 비밀번호는 문서대로 7~8자.
- 성공 HTTP 204. 현재 비밀번호 불일치는 401, 새 비밀번호 형식 오류는 400.
- 적용 규칙: USR-UC-022, 026~027, 031.
- 설계 제안: 비밀번호 변경 후 현재/다른 장치의 기존 세션을 유지한다. 
- 문서에 없는 전체 강제 로그아웃 정책을 이번에 추가하지 않는다.

## 공통 구현 기준

- 이 계획은 승인 전 초안이다. 
- 구현·Git 작업·승인 DB 변경은 수행하지 않는다.
- Task는 API별 PR, Sub-Task는 계층 책임별 Commit 단위다. 
- 각 계층 Commit 안에서 실패 테스트 → 구현 → 리팩터링 순서로 진행한다.
- 전체 정책·의존성·기존 JPA 모델 유지 제안은 같은 디렉터리의 `README.md`를 함께 검토한다.
- 변경 대상은 저장소 상대 경로이며, 기존 구현이 충분한 경우 중복 코드·의미 없는 커밋을 만들지 않는다.

## 참고 문서

- D1: `.agents/infos/domain/user/aggregate-root.md`
- D3: `.agents/infos/domain/user/usecase.md`
- A3: `.agents/infos/architecture/convention/domain/domain.md`
- A4: `.agents/infos/architecture/convention/persist/Repository.md`
- A5: `.agents/infos/architecture/convention/application/application.md`
- A6: `.agents/infos/architecture/convention/application/UseCaseImpl.md`
- A7: `.agents/infos/architecture/convention/presentation/presentation.md`
- A11: `.agents/infos/architecture/exception.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. Domain — 기존 비밀번호 해시 변경 행위 검증

### 참고 문서

D1, A3, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/domain/User.java`
- `src/test/java/com/ecommerce/project/user/internal/domain/UserTest.java`

### 자세한 설명

기존 changePasswordHash()를 재사용한다. 
유효한 새 해시로만 변경되며 잘못된 해시 입력 시 기존 해시가 보존되는 테스트를 필요한 만큼 보완한다. 
원문 비밀번호·PasswordEncoder·Redis를 Domain에 추가하지 않는다.

### Commit

- `test: 비밀번호 해시 변경 실패 시 상태 보존 검증`

## SUB-TASK-002. Application — 현재 비밀번호 확인과 해시 변경

### 참고 문서

D3, A4, A5, A6, A11, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/application/usecase/ChangePasswordUseCase.java`
- `src/main/java/com/ecommerce/project/user/internal/application/command/ChangePasswordCommand.java`
- `src/main/java/com/ecommerce/project/user/internal/application/result/ChangePasswordResult.java`
- `src/main/java/com/ecommerce/project/user/internal/application/ChangePasswordUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/user/internal/exception/UserErrorCode.java`
- `src/test/java/com/ecommerce/project/user/internal/application/ChangePasswordUseCaseImplTest.java`

### 자세한 설명

변경용 잠금 조회로 ACTIVE 계정을 읽고 BCrypt matches로 currentPassword를 검증한다. 
새 비밀번호 길이를 확인하고 새 해시를 생성해 User.changePasswordHash()로 변경한다. 
하나의 DB 트랜잭션으로 대조·변경을 처리해 동시 변경의 오래된 비밀번호 검증이 통과하지 않게 한다. 
원문을 Command 밖으로 반환하거나 로그에 남기지 않는다. 
불일치·6/7/8/9자 경계·실패 시 기존 해시 보존·동시 변경을 검증한다.

### Commit

- `feat: 본인 비밀번호 변경 유스케이스 구현`

## SUB-TASK-003. Presentation — 비밀번호 변경 HTTP API

### 참고 문서

D3, A7, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/presentation/controller/UserController.java`
- `src/main/java/com/ecommerce/project/user/internal/presentation/request/ChangePasswordReq.java`
- `src/test/java/com/ecommerce/project/user/ChangePasswordApiIntegrationTest.java`

### 자세한 설명

PATCH /users/me/password에서 인증된 userId와 두 비밀번호를 Command로 전달한다. 
204 응답에 Body·해시를 포함하지 않는다. 
변경 후 기존 비밀번호 로그인 실패·새 비밀번호 로그인 성공, 타 계정 불변, 형식 오류·미인증·탈퇴·동일 Origin 검증과 기존 세션 유지 계약을 검증한다.

### Commit

- `feat: 비밀번호 변경 HTTP API 구현`

## 최종 검증 조건

- [ ] 현재 비밀번호 대조가 성공한 본인만 새 해시로 변경되며 실패하면 기존 해시가 보존된다.
- [ ] 변경 후 새 비밀번호만 로그인에 성공하고 민감 정보가 응답·로그에 없다.
- [ ] 관련 단위·기술 연동·HTTP/계약 테스트 및 `./gradlew test build`가 통과한다. Docker/MySQL 미제공 등 실행 불가 조건은 실행기 결과로 보고하고 통과로 간주하지 않는다.
- [ ] 승인 후 Workspace → Implementation → Review → Publish 실행기의 검증으로 완료 여부를 확인한다.
