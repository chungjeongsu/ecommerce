# 내 정보 조회 API 구현 계획

## 작업 정보

- task_id: TASK-004
- depends_on: [TASK-003]
- branch_name: main-task-004
- worktree: .worktree/01a2bafe-7a62-7142-8ee5-5d41c077a355/task-004

## 목적

인증된 사용자가 자신의 공개 계정 정보만 조회한다.

## 작업 범위

- 입력: 세션 Cookie. userId 경로·쿼리·Body 입력을 받지 않는다.
- 성공 HTTP 200: `userId`, `name`, `email`, `role`, `status`.
- 적용 규칙: USR-UC-022~023, 031. 미인증·만료·탈퇴 계정은 401.
- Domain·Infra·Repository는 기존 행위와 조회를 재사용하며 형식적인 신규 계층 파일을 만들지 않는다.

## 공통 구현 기준

- 이 계획은 승인 전 초안이다. 구현·Git 작업·승인 DB 변경은 수행하지 않는다.
- Task는 API별 PR, Sub-Task는 계층 책임별 Commit 단위다. 각 계층 Commit 안에서 실패 테스트 → 구현 → 리팩터링 순서로 진행한다.
- 전체 정책·의존성·기존 JPA 모델 유지 제안은 같은 디렉터리의 `README.md`를 함께 검토한다.
- 변경 대상은 저장소 상대 경로이며, 기존 구현이 충분한 경우 중복 코드·의미 없는 커밋을 만들지 않는다.

## 참고 문서

- D1: `.agents/infos/domain/user/aggregate-root.md`
- D3: `.agents/infos/domain/user/usecase.md`
- A5: `.agents/infos/architecture/convention/application/application.md`
- A6: `.agents/infos/architecture/convention/application/UseCaseImpl.md`
- A7: `.agents/infos/architecture/convention/presentation/presentation.md`
- A11: `.agents/infos/architecture/exception.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. Application — 본인 정보 조회 유스케이스

### 참고 문서

D1, D3, A5, A6, A11, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/application/usecase/GetCurrentUserUseCase.java`
- `src/main/java/com/ecommerce/project/user/internal/application/command/GetCurrentUserCommand.java`
- `src/main/java/com/ecommerce/project/user/internal/application/result/GetCurrentUserResult.java`
- `src/main/java/com/ecommerce/project/user/internal/application/GetCurrentUserUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/user/internal/application/GetCurrentUserUseCaseImplTest.java`

### 자세한 설명

공통 인증 결과에서 받은 userId로 조회하고 ACTIVE를 확인한다. 
readOnly 트랜잭션으로 기존 findById를 사용한다. 
Session ID·비밀번호 해시를 Result에 담지 않는다. 
인증 직후 계정이 탈퇴/삭제된 경우에도 401로 처리한다. 
본인 정보·미존재·탈퇴 분기를 단위 테스트로 검증한다.

### Commit

- `feat: 본인 사용자 정보 조회 유스케이스 구현`

## SUB-TASK-002. Presentation — 내 정보 조회 HTTP API

### 참고 문서

D3, A7, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/presentation/controller/UserController.java`
- `src/main/java/com/ecommerce/project/user/internal/presentation/response/GetCurrentUserRes.java`
- `src/test/java/com/ecommerce/project/user/GetCurrentUserApiIntegrationTest.java`

### 자세한 설명

GET /users/me는 인증 필터가 검증한 AuthenticatedUser를 @CurrentUser 인자로 주입받아 Command로 변환한다.
ArgumentResolver는 요청 속성의 결과만 전달하며 세션을 다시 검증하지 않는다. 
사용자 A의 Cookie로 사용자 B의 식별자를 추가해도 B의 정보가 조회되지 않는지 검증한다. 
유효·없는·만료 Cookie, 탈퇴 후 기존 Cookie의 응답과 민감 필드 미노출, Cache-Control: no-store를 확인한다.

### Commit

- `feat: 내 정보 조회 HTTP API 구현`

## 최종 검증 조건

- [ ] 서로 다른 사용자 Cookie가 각각 본인 정보만 반환한다.
- [ ] 미인증·만료·탈퇴는 401이며 원문·해시·Session ID가 JSON에 없다.
- [ ] 관련 단위·기술 연동·HTTP/계약 테스트 및 `./gradlew test build`가 통과한다. Docker/MySQL 미제공 등 실행 불가 조건은 실행기 결과로 보고하고 통과로 간주하지 않는다.
- [ ] 승인 후 Workspace → Implementation → Review → Publish 실행기의 검증으로 완료 여부를 확인한다.
