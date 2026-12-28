# 로그아웃 API 구현 계획

## 작업 정보

- task_id: TASK-003
- depends_on: [TASK-002]
- branch_name: main-task-003
- worktree: .worktree/01a2bafe-7a62-7142-8ee5-5d41c077a355/task-003

## 목적

현재 브라우저의 세션만 서버에서 무효화하고 같은 Cookie를 삭제한다.

## 작업 범위

- 요청 Body 없음. Cookie의 현재 Session ID만 처리한다.
- 성공 HTTP 204 + Cookie 삭제. 다른 장치의 세션은 유지한다.
- 적용 규칙: USR-UC-005~007. 설계 제안: 이미 로그아웃했거나 Cookie가 없어도 204로 처리한다.
- 서버 프로세스의 로컬 메모리 세션 저장소에서 현재 세션만 삭제한다. 외부 세션 저장소 장애용 503 계약은 두지 않는다.

## 공통 구현 기준

- 이 계획은 승인 전 초안이다. 구현·Git 작업·승인 DB 변경은 수행하지 않는다.
- Task는 API별 PR, Sub-Task는 계층 책임별 Commit 단위다. 각 계층 Commit 안에서 실패 테스트 → 구현 → 리팩터링 순서로 진행한다.
- 이번 세션 인증 변경의 공통 흐름·실패 처리·승인 범위는 `notes/session-authentication.md`를 함께 검토한다.
- 변경 대상은 저장소 상대 경로이며, 기존 구현이 충분한 경우 중복 코드·의미 없는 커밋을 만들지 않는다.

## 참고 문서

- D3: `.agents/infos/domain/user/usecase.md`
- A5: `.agents/infos/architecture/convention/application/application.md`
- A6: `.agents/infos/architecture/convention/application/UseCaseImpl.md`
- A7: `.agents/infos/architecture/convention/presentation/presentation.md`
- A4: `.agents/infos/architecture/convention/persist/Repository.md`
- A11: `.agents/infos/architecture/exception.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. Persist — 현재 로컬 메모리 세션 삭제

### 참고 문서

D3, A4, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/persist/UserSessionRepository.java`
- `src/main/java/com/ecommerce/project/user/internal/persist/InMemoryUserSessionRepositoryImpl.java`
- `src/test/java/com/ecommerce/project/user/internal/persist/InMemoryUserSessionRepositoryImplTest.java`

### 자세한 설명

UserSessionRepository에 현재 Session ID 하나를 삭제하는 계약을 추가한다.
sessionId로 소유 userId를 찾은 뒤 TASK-002의 공통 사용자 잠금을 획득하고 항목을 재확인한다. 같은 잠금 안에서 세션 본 저장소와 사용자별 Session ID 집합에서 해당 ID를 함께 제거하고 빈 집합은 정리한다.
이미 삭제됐거나 없는 세션은 성공으로 처리한다. 소유 계정을 찾기 위한 DB 조회는 하지 않는다.
현재 세션만 삭제하고 같은 사용자의 다른 장치 세션은 유지한다. 만료 정리·로그인·전체 무효화와 같은 자료구조/잠금 규약을 사용한다.
단위 테스트로 단건 삭제·반복 삭제·빈 목록 정리·타 장치/타 사용자 보존, 세션 갱신·전체 삭제와의 경합 후 세션 재생성 없음과 목록 일치를 검증한다.

### Commit

- `feat: 현재 사용자 세션 삭제 구현`

## SUB-TASK-002. Application — 로그아웃 유스케이스

### 참고 문서

D3, A5, A6, A11, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/application/usecase/LogoutUserUseCase.java`
- `src/main/java/com/ecommerce/project/user/internal/application/command/LogoutUserCommand.java`
- `src/main/java/com/ecommerce/project/user/internal/application/result/LogoutUserResult.java`
- `src/main/java/com/ecommerce/project/user/internal/application/LogoutUserUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/user/internal/application/LogoutUserUseCaseImplTest.java`

### 자세한 설명

현재 Session ID만 전달받아 삭제한다. 세션이 없거나 만료돼도 로그아웃할 수 있으므로 이 API에 공통 ACTIVE 인증을 강제하지 않는다. 빈 Cookie는 세션 Repository에 전달하지 않는다. Cookie 삭제 의도는 Result로 전달하고 HTTP 헤더 작성은 Presentation에 맡긴다. 동일 Origin 검증은 유지한다. 정상·반복·Cookie 없음·타 장치 유지·서버 재시작 후 세션 부재 시나리오를 검증한다. 로그아웃은 UserSessionRepository만 사용하고 계정 DB를 조회하지 않는다.

### Commit

- `feat: 로그아웃 유스케이스 구현`

## SUB-TASK-003. Presentation — 로그아웃 HTTP API

### 참고 문서

D3, A7, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/presentation/controller/AuthController.java`
- `src/main/java/com/ecommerce/project/user/internal/presentation/auth/UserSessionCookie.java`
- `src/test/java/com/ecommerce/project/user/LogoutUserApiIntegrationTest.java`

### 자세한 설명

POST /auth/logout에서 Cookie를 Command로 변환하고 204를 반환한다. 발급 때와 같은 Cookie 이름·Path·보안 속성에 Max-Age=0을 적용한다. 두 장치로 로그인 후 한쪽만 로그아웃하고 다른 장치의 세션이 계속 유효한지 확인한다. 반복 로그아웃과 동일 Origin 검증, 재시작 후 기존 Cookie의 로그아웃 동작을 테스트로 검증한다.

### Commit

- `feat: 로그아웃 HTTP API 및 Cookie 삭제`

## 최종 검증 조건

- [ ] 현재 Session ID는 본 저장소·사용자별 목록에서 함께 제거되고 응답 Cookie는 삭제된다. 계정 DB는 조회하지 않는다.
- [ ] 다중 장치 중 다른 세션이 유지되며 반복 요청·삭제 경합·재시작 이후 동작을 검증한다.
- [ ] 관련 단위·기술 연동·HTTP/계약 테스트 및 `./gradlew test build`가 통과한다. Docker/MySQL 미제공 등 실행 불가 조건은 실행기 결과로 보고하고 통과로 간주하지 않는다.
- [ ] 승인 후 Workspace → Implementation → Review → Publish 실행기의 검증으로 완료 여부를 확인한다.
