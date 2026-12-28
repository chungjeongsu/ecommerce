# 회원 탈퇴 API 구현 계획

## 작업 정보

- task_id: TASK-007
- depends_on: [TASK-006]
- branch_name: main-task-007
- worktree: .worktree/01a2bafe-7a62-7142-8ee5-5d41c077a355/task-007

## 목적

본인 계정을 WITHDRAWN으로 논리 삭제하고 기존 주문·결제 이력과 사용자 ID를 보존한다.

## 작업 범위

- 입력: 세션 Cookie. 문서에 없는 비밀번호 재입력·이력 삭제·타 계정 지정은 추가하지 않는다.
- 성공 HTTP 204 + 현재 Cookie 삭제. 이후 모든 장치의 기존 세션으로 새 기능을 사용할 수 없다.
- 적용 규칙: USR-AGG-006, USR-OBJ-003~005, USR-UC-018, 031.
- 인증은 메모리 세션만 사용한다. 탈퇴는 사용자 그룹 인증 차단 → DB 탈퇴 커밋 → 모든 장치 세션 삭제 → 현재 Cookie 삭제 순서로 처리한다.
- DB와 메모리를 하나의 트랜잭션으로 묶지 않는다. 공통 사용자 잠금을 DB 커밋과 전체 세션 삭제가 끝날 때까지 유지해 로그인·세션 인증과 직렬화한다.
- DB 실패 시 차단 상태를 되돌리고 세션·Cookie를 유지한다. DB 커밋 후 정리 실패 시 인증 차단은 유지하며 성공 응답을 반환하지 않는다.

## 공통 구현 기준

- 이 계획은 승인 전 초안이다. 구현·Git 작업·승인 DB 변경은 수행하지 않는다.
- Task는 API별 PR, Sub-Task는 계층 책임별 Commit 단위다. 각 계층 Commit 안에서 실패 테스트 → 구현 → 리팩터링 순서로 진행한다.
- 이번 세션 인증 변경의 공통 흐름·실패 처리·승인 범위는 `notes/session-authentication.md`를 함께 검토한다.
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
- A13: `.agents/infos/architecture/convention/application/UseCaseFacade.md`
- A11: `.agents/infos/architecture/exception.md`
- A12: `.agents/infos/architecture/tool/flyway.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. Domain — 기존 탈퇴 상태 전이 재사용

### 참고 문서

D1, D2, A3, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/domain/User.java`
- `src/test/java/com/ecommerce/project/user/internal/domain/UserTest.java`

### 자세한 설명

기존 withdraw()의 ACTIVE→WITHDRAWN 전이와 재활성화 불가 규칙을 재사용한다. 
기존 테스트를 먼저 확인하고 재탈퇴 실패 시 사용자 ID·이름·이메일·역할·해시가 보존되는 관찰 가능한 경계 조건만 보완한다. 
물리 삭제나 로컬 메모리 세션 처리를 Domain에 추가하지 않는다.
추가 검증이 불필요하면 기존 코드와 테스트를 그대로 재사용하며 빈 커밋을 만들지 않는다.

### Commit

- `test: 사용자 탈퇴 실패 시 계정 정보 보존 검증`

## SUB-TASK-002. Persist — 논리 탈퇴 저장과 가입 경합 검증

### 참고 문서

D1, D2, D3, A3, A4, A12, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/persist/UserRepository.java`
- `src/test/java/com/ecommerce/project/user/internal/persist/UserRepositoryTest.java`

### 자세한 설명

기존 withdraw() 결과를 저장한다. 
TASK-002의 사용자 세션 잠금을 먼저 얻은 후 DB 트랜잭션 안에서 가입과 같은 이메일 기준 잠금 규약을 적용하고 대상 계정 상태를 확인한다. 
이름·비밀번호 변경과도 잠금 순서를 일관되게 유지한다. 
실제 MySQL에서 탈퇴 상태 저장 후 사용자 행·ID·해시·역할이 남고 물리 DELETE나 Order/Payment 갱신이 발생하지 않는지 검증한다. 
기존 스키마와 이력 FK를 변경하지 않는다. 
가입/탈퇴 경합에서 탈퇴 이력 검사를 우회하지 않는지 검증한다.

### Commit

- `test: 사용자 논리 탈퇴 저장 및 이력 보존 검증`

## SUB-TASK-003. Persist — 사용자 전체 세션 차단·삭제

### 참고 문서

D3, A4, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/persist/UserSessionRepository.java`
- `src/main/java/com/ecommerce/project/user/internal/persist/InMemoryUserSessionRepositoryImpl.java`
- `src/test/java/com/ecommerce/project/user/internal/persist/InMemoryUserSessionRepositoryImplTest.java`

### 자세한 설명

TASK-002의 사용자별 Session ID 목록과 공통 잠금을 사용해 사용자 그룹 인증 차단·차단 복구·모든 세션 삭제 계약을 추가한다.
그룹이 차단된 동안 세션 인증·갱신·신규 발급을 허용하지 않는다. 차단 상태는 사용자 계정의 도메인 상태가 아니라 임시 세션 저장소의 기술적 상태다.
전체 삭제는 본 저장소와 사용자별 목록의 모든 항목을 같은 사용자 잠금 안에서 제거한다. 다른 사용자 항목은 유지한다.
DB 커밋 전 실패에 대해서만 이전 차단 상태를 복구할 수 있게 한다. DB 커밋 후 정리 실패 시에는 차단 상태를 유지하고 이후 정리 재시도 시 같은 결과가 되도록 한다.
삭제가 완료돼 남은 세션이 없으면 필요 없는 인덱스·차단 메타데이터도 정리한다. 이후 로그인은 DB의 WITHDRAWN을 다시 확인하므로 재발급되지 않는다.

실제 메모리 저장소 테스트로 두 장치 전체 삭제·타 사용자 보존·반복 삭제·차단 중 조회/발급 거부·롤백 시 복구·정리 실패 시 차단 유지와 갱신/로그아웃/정리 경합을 검증한다.
DB 업무 규칙과 트랜잭션 실행은 Repository에 넣지 않는다.

### Commit

- `feat: 사용자 전체 세션 차단과 일괄 삭제 구현`

## SUB-TASK-004. Application — 탈퇴 트랜잭션과 전체 세션 무효화 조정

### 참고 문서

D1, D3, A5, A6, A13, A11, T1

### 변경 대상

- `.agents/infos/domain/user/usecase.md`
- `src/main/java/com/ecommerce/project/user/internal/application/usecase/WithdrawUserUseCase.java`
- `src/main/java/com/ecommerce/project/user/internal/application/command/WithdrawUserCommand.java`
- `src/main/java/com/ecommerce/project/user/internal/application/result/WithdrawUserResult.java`
- `src/main/java/com/ecommerce/project/user/internal/application/WithdrawUserUseCaseFacade.java`
- `src/main/java/com/ecommerce/project/user/internal/application/WithdrawUserUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/user/internal/application/WithdrawUserUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/user/internal/application/WithdrawUserUseCaseFacadeTest.java`
- `src/test/java/com/ecommerce/project/user/UserSessionRevocationIntegrationTest.java`

### 자세한 설명

WithdrawUserUseCaseFacade가 공통 사용자 잠금을 얻고 사용자 그룹 인증을 일시 차단한 뒤 별도 프록시의 WithdrawUserUseCaseImpl을 호출한다.
Impl은 DB 트랜잭션 안에서 본인 계정을 조회·ACTIVE 확인·withdraw·저장한다. 사용자 세션 잠금 → 기존 이메일/계정 DB 잠금 순서를 유지한다.
Impl의 정상 반환으로 DB 커밋이 완료된 뒤 Facade가 모든 세션을 삭제하고 성공 Result를 반환한다. 잠금은 전체 삭제가 끝나거나 실패 상태가 확정될 때까지 유지한다.
외부 WithdrawUserUseCase Bean은 Facade 한 개이며 Impl은 단계별 DB 행위를 제공한다. Facade에는 트랜잭션을 중복 선언하지 않고 자기 호출로 커밋 경계를 흐리지 않는다.

DB 롤백/커밋 실패 시 메모리 차단 상태를 원복하고 기존 세션을 유지하며 Cookie 삭제 의도를 반환하지 않는다.
DB 커밋 이후 세션 정리에 실패하면 WITHDRAWN 상태를 되돌리지 않는다. 해당 사용자 그룹은 계속 차단하고 오류를 반환해 살아 있는 세션으로 재인증되지 않게 한다. 정리는 반복 실행할 수 있어야 한다.
정상 탈퇴 후 다른 브라우저의 Cookie는 남아 있어도 세션이 없으므로 401이며 재로그인도 DB 상태 검증에서 거부한다.

문서에 탈퇴 시 모든 장치의 세션을 무효화한다는 정책을 반영한다. 인증용 DB 재조회 코드를 다시 추가하지 않는다.
단위 테스트는 DB 전이·Facade 조정·실패 분기를 나누고, 실제 MySQL·메모리 저장소·공통 잠금을 사용한 통합 테스트로 로그인 먼저/탈퇴 먼저의 두 경합, 인증 대기 중 탈퇴 완료, DB 실패 시 세션 보존, 커밋 후 정리 실패의 인증 차단을 검증한다.
탈퇴 전에 이미 인증을 통과한 업무 요청을 취소하는 기능은 추가하지 않는다. 해당 업무의 ACTIVE 검증과 DB 트랜잭션 규칙은 유지한다.

### Commit

- `feat: 탈퇴 커밋과 모든 장치 세션 무효화 조정`

## SUB-TASK-005. Presentation — 탈퇴 HTTP API와 전체 흐름 검증

### 참고 문서

D3, A7, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/presentation/controller/UserController.java`
- `src/main/java/com/ecommerce/project/user/internal/presentation/auth/UserSessionCookie.java`
- `src/test/java/com/ecommerce/project/user/WithdrawUserApiIntegrationTest.java`

### 자세한 설명

DELETE /users/me를 본인 Command에 연결한다. DB 커밋과 모든 세션 삭제가 완료된 성공에만 204와 현재 Cookie 삭제를 적용하고 동일 Origin 검증을 유지한다. 가입→두 장치 로그인→탈퇴→두 Cookie 모두 본인 API 접근 차단→재로그인/재가입 거부를 통합 검증한다. 사용자별 세션 목록까지 비워졌는지 확인하고 다른 계정·역할·Order/Payment 이력이 영향을 받지 않는지 확인한다. 실패 응답에서는 탈퇴 성공으로 처리하거나 Cookie 삭제를 요청하지 않는다. 개인정보 물리 삭제는 별도 요구사항으로 남긴다.

### Commit

- `feat: 회원 탈퇴 HTTP API 및 세션 차단 검증`

## 최종 검증 조건

- [ ] 사용자 행을 보존한 채 WITHDRAWN으로 전이하며 기존 주문·결제 이력을 변경하지 않는다.
- [ ] 탈퇴 성공 전 해당 사용자의 모든 세션·인덱스가 삭제되고 기존 모든 장치 Cookie·재로그인·재가입이 차단된다. 다른 사용자는 유지된다.
- [ ] DB 실패 시 세션을 유지하고 차단 상태를 복구하며 Cookie 삭제를 요청하지 않는다. 커밋 후 정리 실패 시에는 인증 차단을 유지하고 성공으로 응답하지 않는다.
- [ ] 로그인·인증·로그아웃·탈퇴가 같은 사용자 잠금을 사용하며 탈퇴 완료 이후 신규 세션 발급·만료 세션 부활·기존 세션 인증이 발생하지 않는다.
- [ ] 관련 단위·기술 연동·HTTP/계약 테스트 및 `./gradlew test build`가 통과한다. Docker/MySQL 미제공 등 실행 불가 조건은 실행기 결과로 보고하고 통과로 간주하지 않는다.
- [ ] 승인 후 Workspace → Implementation → Review → Publish 실행기의 검증으로 완료 여부를 확인한다.
