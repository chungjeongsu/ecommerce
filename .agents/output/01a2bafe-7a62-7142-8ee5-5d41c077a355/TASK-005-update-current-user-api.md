# 내 이름 변경 API 구현 계획

## 작업 정보

- task_id: TASK-005
- depends_on: [TASK-004]
- branch_name: main-task-005
- worktree: .worktree/01a2bafe-7a62-7142-8ee5-5d41c077a355/task-005

## 목적

인증된 사용자의 이름만 변경하고 이메일·역할·비밀번호는 유지한다.

## 작업 범위

- 입력: 세션 Cookie와 `name`. 변경 대상 ID는 인증 결과에서만 받는다.
- 성공 HTTP 200: 변경된 `userId`, `name`.
- 적용 규칙: USR-AGG-002~005, USR-UC-022~025, 031.
- 기존 User.changeName()을 재사용한다. Domain/Persist 재작성과 별도 Infra 구성은 하지 않는다.

## 공통 구현 기준

- 이 계획은 승인 전 초안이다. 구현·Git 작업·승인 DB 변경은 수행하지 않는다.
- Task는 API별 PR, Sub-Task는 계층 책임별 Commit 단위다. 
- 각 계층 Commit 안에서 실패 테스트 → 구현 → 리팩터링 순서로 진행한다.
- 전체 정책·의존성·기존 JPA 모델 유지 제안은 같은 디렉터리의 `README.md`를 함께 검토한다.
- 변경 대상은 저장소 상대 경로이며, 기존 구현이 충분한 경우 중복 코드·의미 없는 커밋을 만들지 않는다.

## 참고 문서

- D1: `.agents/infos/domain/user/aggregate-root.md`
- D3: `.agents/infos/domain/user/usecase.md`
- A4: `.agents/infos/architecture/convention/persist/Repository.md`
- A5: `.agents/infos/architecture/convention/application/application.md`
- A6: `.agents/infos/architecture/convention/application/UseCaseImpl.md`
- A7: `.agents/infos/architecture/convention/presentation/presentation.md`
- A11: `.agents/infos/architecture/exception.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. Application — 본인 이름 변경 유스케이스

### 참고 문서

D1, D3, A4, A5, A6, A11, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/application/usecase/UpdateUserUseCase.java`
- `src/main/java/com/ecommerce/project/user/internal/application/command/UpdateUserCommand.java`
- `src/main/java/com/ecommerce/project/user/internal/application/result/UpdateUserResult.java`
- `src/main/java/com/ecommerce/project/user/internal/application/UpdateUserUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/user/internal/application/UpdateUserUseCaseImplTest.java`

### 자세한 설명

인증 userId로 사용자를 변경용 조회하고 ACTIVE 확인 후 기존 changeName()을 호출한다. 
기존 이름의 앞뒤 공백 제거와 2~6자 규칙을 그대로 적용한다. 
변경 트랜잭션을 Impl이 소유하고 탈퇴와의 경합 시 변경이 뒤늦게 덮어쓰지 않게 변경용 조회 잠금을 사용한다. 
비밀번호·역할·이메일을 Command에 포함하지 않는다. 
1·2·6·7자, 공백 이름, 탈퇴 계정, 변경 실패 시 원래 이름 유지, 다른 속성 보존을 검증한다.

### Commit

- `feat: 본인 사용자 이름 변경 유스케이스 구현`

## SUB-TASK-002. Persist — 이름 변경 저장과 계정 변경 잠금 검증

### 참고 문서

D1, D3, A4, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/persist/UserRepository.java`
- `src/test/java/com/ecommerce/project/user/internal/persist/UserRepositoryTest.java`

### 자세한 설명

userId 기반 변경용 잠금 조회를 제공하고 이후 비밀번호 변경·탈퇴에서도 공유한다. 
실제 MySQL에서 변경한 이름의 재조회, 실패 시 롤백, 역할/이메일/비밀번호 해시 보존을 검증한다. 
가입·탈퇴의 이메일 잠금과 잠금 순서가 모순되지 않게 정의한다. 
User 테이블 구조와 기존 JPA 모델을 변경하지 않는다.

### Commit

- `feat: 사용자 정보 변경용 잠금 조회 구현`

## SUB-TASK-003. Presentation — 본인 이름 변경 HTTP API

### 참고 문서

D3, A7, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/presentation/controller/UserController.java`
- `src/main/java/com/ecommerce/project/user/internal/presentation/request/UpdateUserReq.java`
- `src/main/java/com/ecommerce/project/user/internal/presentation/response/UpdateUserRes.java`
- `src/test/java/com/ecommerce/project/user/UpdateUserApiIntegrationTest.java`

### 자세한 설명

PATCH /users/me의 name만 Command로 전달한다. 
임의의 userId·role·email 필드가 들어오더라도 변경에 사용하지 않는다. 
정상 응답, 이름 형식 400, 미인증/탈퇴 401, 타 계정 불변, 동일 Origin 검증과 저장 실패 롤백을 통합 테스트로 검증한다.

### Commit

- `feat: 내 이름 변경 HTTP API 구현`

## 최종 검증 조건

- [ ] 본인의 이름만 변경되고 이메일·역할·해시는 보존된다.
- [ ] 형식 오류·탈퇴·다른 사용자 지정 입력으로 타 계정이나 금지 속성이 바뀌지 않는다.
- [ ] 관련 단위·기술 연동·HTTP/계약 테스트 및 `./gradlew test build`가 통과한다. Docker/MySQL 미제공 등 실행 불가 조건은 실행기 결과로 보고하고 통과로 간주하지 않는다.
- [ ] 승인 후 Workspace → Implementation → Review → Publish 실행기의 검증으로 완료 여부를 확인한다.
