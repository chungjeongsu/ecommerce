# 로그인 API 구현 계획

## 작업 정보

- task_id: TASK-002
- depends_on: [TASK-001]
- branch_name: main-task-002
- worktree: .worktree/01a2bafe-7a62-7142-8ee5-5d41c077a355/task-002

## 목적

이메일·역할·비밀번호로 인증하고 장치별 서버 프로세스 로컬 메모리 세션을 발급한다. 이후 User HTTP API가 재사용할 세션 해석 흐름도 제공한다.

## 작업 범위

- 입력: `email`, `role`, `password`. 동일 이메일의 두 역할을 구분하기 위해 역할을 필수로 받는다.
- 성공: HTTP 200, 사용자 공개 정보와 `Set-Cookie`; Session ID는 응답 JSON에 포함하지 않는다.
- 적용 규칙: USR-UC-001~006, 008~015, 022, 031.
- 인증 실패는 계정 존재 여부와 무관하게 같은 HTTP 401 응답. Redis 연결·타임아웃·장애용 503 계약은 이번 범위에서 제거한다.
- 미사용 만료 30분, 절대 만료 8시간, 세션 수 무제한. 새 로그인은 새 Session ID를 발급하고 다른 장치의 세션을 제거하지 않는다.
- 사용자의 최신 요청에 따라 USR-UC-001의 Redis 저장 방식을 로컬 메모리로 대체한다. 단일 서버 프로세스만 지원하며 서버 재시작 시 세션은 소실되고 서버 간에는 공유되지 않는다.
- 기존 세션의 인증은 메모리 저장소의 존재·만료·사용자 그룹 차단 상태만 확인하며 계정 DB를 조회하지 않는다. 사용자 역할은 가입 후 불변이며 세션 발급 시 저장한 role을 사용한다.
- 탈퇴 시 전체 세션 삭제와 발급/검증 동기화는 TASK-007에서 완성한다.
- 이번 인증 적용 범위는 User HTTP API다. Product·Inventory의 sellerId 입력을 세션 정보로 바꾸는 작업은 별도 후속 계획으로 둔다.

## 공통 구현 기준

- 이 계획은 승인 전 초안이다. 구현·Git 작업·승인 DB 변경은 수행하지 않는다.
- Task는 API별 PR, Sub-Task는 계층 책임별 Commit 단위다. 각 계층 Commit 안에서 실패 테스트 → 구현 → 리팩터링 순서로 진행한다.
- 이번 세션 인증 변경의 공통 흐름·실패 처리·승인 범위는 `notes/session-authentication.md`를 함께 검토한다.
- 변경 대상은 저장소 상대 경로이며, 기존 구현이 충분한 경우 중복 코드·의미 없는 커밋을 만들지 않는다.

## 참고 문서

- D3: `.agents/infos/domain/user/usecase.md`
- A4: `.agents/infos/architecture/convention/persist/Repository.md`
- A5: `.agents/infos/architecture/convention/application/application.md`
- A6: `.agents/infos/architecture/convention/application/UseCaseImpl.md`
- A7: `.agents/infos/architecture/convention/presentation/presentation.md`
- A13: `.agents/infos/architecture/convention/application/UseCaseFacade.md`
- A9: `.agents/infos/architecture/convention/config/Configuration.md`
- A11: `.agents/infos/architecture/exception.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. Config — 로컬 메모리·시간·세션 Cookie 설정

### 참고 문서

D3, A9, A11, T1

### 변경 대상

- `.agents/infos/domain/user/usecase.md`
- `src/main/resources/application.yaml`
- `src/test/resources/application.yaml`
- `src/main/java/com/ecommerce/project/user/internal/config/UserSessionConfig.java`
- `src/main/java/com/ecommerce/project/user/internal/persist/UserSessionLock.java`
- `src/main/java/com/ecommerce/project/user/internal/config/UserSessionProperties.java`

### 자세한 설명

사용자의 로컬 메모리 전환 요청과 인증 시 DB 재조회 없이 탈퇴 시 모든 세션을 무효화하는 정책을 도메인 유스케이스 문서에 반영하는 작업을 포함한다. 
현재 계획 세션에서는 도메인 원문을 수정하지 않고 구현 단계에서 함께 갱신한다. 
주입 가능한 Clock, 안전한 난수 Session ID 생성기, 프로세스 단위 싱글턴 InMemoryUserSessionRepositoryImpl과 공통 UserSessionLock을 구성한다. 저장소·로그인 Facade·탈퇴 Facade는 같은 잠금 인스턴스를 사용한다. 
ConcurrentHashMap은 인스턴스 필드로 소유해 애플리케이션 컨텍스트 간 상태를 공유하지 않는다. 
Redis·Spring Session·캐시 라이브러리 의존성 및 외부 저장소 설정을 추가하지 않는다. 
세션 Cookie 이름은 ECOMMERCE_SESSION, Path=/, HttpOnly, Secure, SameSite=Strict로 제안하며 삭제 시 같은 속성을 사용한다. 
30분/8시간 정책은 유지하고 설정은 Cookie·허용 Origin 등 기술 설정을 담는다. 
Cookie Max-Age는 8시간을 넘지 않으며 로컬 세션 저장소의 검증을 최종 기준으로 삼는다. 
비밀번호나 Session ID가 설정·로그에 남지 않게 한다.

### Commit

- `feat: 사용자 로컬 메모리 세션 및 Cookie 설정`

## SUB-TASK-002. Persist — 이메일·역할 로그인 조회

### 참고 문서

D3, A4, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/persist/UserRepository.java`
- `src/test/java/com/ecommerce/project/user/internal/persist/UserRepositoryTest.java`

### 자세한 설명

`findByEmailAndRole()`로 계정을 조회한다. 
이메일은 입력 그대로 비교한다. 
동일 이메일의 구매자·판매자가 각각 조회되는지, 대소문자 불일치가 다른 계정으로 처리되는지 실제 MySQL로 검증한다. 
ACTIVE 여부와 인증 실패 판단은 Repository가 아니라 Application이 맡는다.

### Commit

- `feat: 이메일 역할 기반 로그인 계정 조회`

## SUB-TASK-003. Persist — 세션 저장소·사용자별 목록·공통 잠금

### 참고 문서

D3, A4, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/persist/UserSessionRepository.java`
- `src/main/java/com/ecommerce/project/user/internal/persist/InMemoryUserSessionRepositoryImpl.java`
- `src/main/java/com/ecommerce/project/user/internal/persist/UserSessionRecord.java`
- `src/main/java/com/ecommerce/project/user/internal/persist/UserSessionLock.java`
- `src/test/java/com/ecommerce/project/user/internal/persist/InMemoryUserSessionRepositoryImplTest.java`
- `src/test/java/com/ecommerce/project/user/internal/persist/UserSessionLockTest.java`

### 자세한 설명

세션 저장소는 `sessionId → UserSessionRecord`와 `userId → Session ID 집합`을 함께 관리한다.
Record에는 userId·role·issuedAt·lastAccessAt만 저장하고 이메일·비밀번호는 저장하지 않는다. ConcurrentHashMap과 사용자별 Session ID 집합은 외부에서 직접 수정할 수 없게 한다.
사용자별 잠금은 유한한 개수의 재진입 가능 잠금으로 구성해 계정별 잠금 객체가 계속 누적되지 않게 한다. 로그인·인증·로그아웃·전체 무효화·만료 정리가 같은 잠금 규약을 공유한다. 잠금은 기술적 동기화만 제공하고 계정 상태·비밀번호 판단은 Application에 둔다.

세션 발급은 ID 충돌 시 기존 항목을 덮어쓰지 않는 원자적 삽입을 사용한다. 본 저장소와 사용자별 목록의 등록은 같은 사용자 잠금 안에서 완료한다.
인증 조회는 먼저 sessionId로 소유 userId를 찾고 해당 사용자 잠금을 얻은 뒤 같은 세션을 다시 조회한다. 이 재확인 전에 읽은 값만으로 인증을 완료하지 않는다.
유효성은 미사용 30분·절대 8시간과 사용자 그룹 차단 상태로 판단한다. 차단된 그룹의 세션은 갱신·신규 발급하지 않는다.
유효한 세션만 lastAccessAt을 갱신하며 issuedAt은 유지한다. 신규 세션 생성으로 처리하지 않고 계정 DB를 조회하지 않는다.

만료 항목 제거 시 사용자별 목록에서도 제거하고 빈 집합을 정리한다. 조회·신규 발급 시 만료 항목을 정리하되 다른 사용자 항목은 해당 사용자의 잠금 아래에서 처리한다. 동시에 서로 다른 사용자 잠금을 중첩 획득하지 않는다.
로그아웃 단건 삭제는 TASK-003, 탈퇴의 차단 상태 전환·전체 삭제는 TASK-007에서 추가하며 이 저장 규약을 그대로 사용한다.
단위 테스트로 발급/조회/갱신/만료의 두 자료구조 일치, ID 충돌, 30분/8시간 경계, 정리 경합, 서로 다른 사용자 격리와 저장소 재생성 후 소실을 검증한다. 스레드 테스트는 동기화 장벽을 사용하고 Thread.sleep을 사용하지 않는다.

### Commit

- `feat: 사용자별 세션 목록 및 공통 동기화 기반 구현`

## SUB-TASK-004. Application — 로그인 인증과 동기화된 세션 발급

### 참고 문서

D3, A5, A6, A13, A11, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/application/usecase/LoginUserUseCase.java`
- `src/main/java/com/ecommerce/project/user/internal/application/command/LoginUserCommand.java`
- `src/main/java/com/ecommerce/project/user/internal/application/result/LoginUserResult.java`
- `src/main/java/com/ecommerce/project/user/internal/application/result/LoginUserAuthenticationResult.java`
- `src/main/java/com/ecommerce/project/user/internal/application/LoginUserUseCaseFacade.java`
- `src/main/java/com/ecommerce/project/user/internal/application/LoginUserUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/user/internal/exception/UserErrorCode.java`
- `src/test/java/com/ecommerce/project/user/internal/application/LoginUserUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/user/internal/application/LoginUserUseCaseFacadeTest.java`

### 자세한 설명

로그인은 이메일·역할로 후보 userId를 조회한 뒤 공통 UserSessionLock으로 해당 사용자 잠금을 얻는다.
잠금 안에서 별도 프록시의 인증 메서드를 호출해 계정의 ACTIVE 상태와 비밀번호를 DB에서 새로 조회·검증한다. 잠금 전에 조회한 계정 스냅샷을 인증에 재사용하지 않는다.
로그인 DB 조회는 이 단계에 필요하며, 제거 대상은 이후 요청마다 수행하던 인증용 DB 조회다.

LoginUserUseCaseFacade는 잠금 획득 → Impl의 계정 재조회·BCrypt 대조 → DB 읽기 트랜잭션 종료 → 새 Session ID 발급·저장 → Result 생성 순서만 조정한다. Impl은 계정 인증과 내부 인증 결과를 반환한다.
외부에 주입되는 LoginUserUseCase Bean은 Facade 한 개로 구성하고 Impl의 내부 단계 메서드를 별도 Spring 프록시로 호출해 자기 호출 트랜잭션 문제와 Bean 중복을 피한다.
발급 시점까지 잠금을 유지하며 TASK-007의 탈퇴 커밋·전체 세션 삭제도 같은 잠금을 사용한다. 탈퇴가 먼저 끝났다면 재조회한 WITHDRAWN 상태로 로그인을 거부하고 새 세션을 생성하지 않는다.

Clock으로 issuedAt·lastAccessAt을 초기화하고 role은 검증한 계정 값으로 저장한다. DB·비밀번호 검증 실패 시 세션·사용자별 목록에 항목을 만들지 않는다.
Result의 Session ID는 Cookie 작성을 위한 내부 결과이며 원문·해시는 포함하지 않는다. 실패 횟수 제한과 기존 장치 세션 삭제는 추가하지 않는다.

Impl 단위 테스트로 계정·비밀번호 검증을, Facade 테스트로 잠금 내부 재조회와 트랜잭션 종료 후 세션 발급 순서를 검증한다.
TASK-007의 통합 테스트에서 로그인/탈퇴가 어느 순서로 시작돼도 탈퇴 완료 후 세션이 다시 생성되지 않는지 검증한다.
Cookie 추출은 SUB-TASK-006, 로그인 HTTP 응답은 SUB-TASK-008에서 담당한다.

### Commit

- `feat: 사용자 잠금 기반 로그인 인증과 세션 발급 조정`

## SUB-TASK-005. Application — DB 조회 없는 세션 인증

### 참고 문서

D3, A5, A6, A11, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/application/usecase/ResolveUserSessionUseCase.java`
- `src/main/java/com/ecommerce/project/user/internal/application/command/ResolveUserSessionCommand.java`
- `src/main/java/com/ecommerce/project/user/internal/application/result/ResolveUserSessionResult.java`
- `src/main/java/com/ecommerce/project/user/internal/application/ResolveUserSessionUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/user/internal/exception/UserErrorCode.java`
- `src/test/java/com/ecommerce/project/user/internal/application/ResolveUserSessionUseCaseImplTest.java`

### 자세한 설명

Cookie 파싱은 인증 필터에 맡기고 Command에는 Session ID만 받는다. UseCase는 Servlet 타입과 계정 UserRepository에 의존하지 않는다.
Clock의 현재 시각으로 UserSessionRepository를 조회해 세션 존재·미사용 30분·절대 8시간·사용자 그룹 차단 상태를 확인한다.
저장소가 공통 사용자 잠금 안에서 세션을 재확인하고 유효한 세션만 lastAccessAt을 갱신한다. issuedAt을 변경하거나 없는 세션을 만들지 않는다.
Result에는 세션에 저장된 userId·role만 반환한다. 이메일·원문 비밀번호·해시·Session ID를 결과에 포함하지 않는다.

탈퇴 차단은 계정 DB 재조회가 아니라 TASK-007의 사용자 그룹 차단과 전체 세션 삭제가 책임진다.
이미 인증을 통과해 실행 중인 업무 요청을 강제로 취소하지는 않지만, 무효화 이후 시작한 인증은 실패해야 한다.
외부 도구의 직접 DB 상태 변경을 자동 감지하는 기능은 이번 단일 프로세스 범위에 포함하지 않는다.

테스트로 유효 세션, Session ID 누락·미존재, 30분/8시간 직전·정각·이후, 반복 요청의 절대 만료 유지, 차단된 그룹, 재시작 후 소실을 검증한다.
계정 Repository를 호출하지 않는 구조와 행위를 검증하고 세션 검증 과정에서 SQL이 실행되지 않는 통합 검증을 추가한다. 테스트용 보호 Controller는 계정 DB를 조회하지 않는 응답을 사용해 업무용 조회와 구분한다.
필터 연결은 SUB-TASK-006, @CurrentUser 주입은 SUB-TASK-007에서 담당한다. Resolver는 검증 UseCase를 다시 호출하지 않는다.

### Commit

- `feat: 메모리 세션 기반 인증 및 인증용 DB 조회 제거`

## SUB-TASK-006. Presentation — 세션 인증 필터

### 참고 문서

D3, A7, A11, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/presentation/auth/UserSessionCookie.java`
- `src/main/java/com/ecommerce/project/user/internal/presentation/auth/UserSessionAuthenticationFilter.java`
- `src/main/java/com/ecommerce/project/user/internal/presentation/auth/AuthenticatedUser.java`
- `src/main/java/com/ecommerce/project/user/internal/config/UserWebConfig.java`
- `src/test/java/com/ecommerce/project/user/internal/presentation/auth/UserSessionCookieTest.java`
- `src/test/java/com/ecommerce/project/user/internal/presentation/auth/UserSessionAuthenticationFilterTest.java`
- `src/test/java/com/ecommerce/project/user/UserSessionAuthenticationIntegrationTest.java`

### 자세한 설명

SUB-TASK-005의 세션 검증 UseCase를 HTTP 요청 앞단에 연결하는 작업만 담당한다.
UserSessionCookie는 설정된 Cookie에서 Session ID를 추출하는 공통 처리를 제공한다.
UserSessionAuthenticationFilter가 Session ID를 ResolveUserSessionUseCase에 전달하고
결과를 불변 AuthenticatedUser로 변환해 서버가 관리하는 요청 속성에 저장한다.
필터는 Repository를 직접 호출하거나 만료·계정 상태 규칙을 복제하지 않는다.

OncePerRequestFilter를 기반으로 UserWebConfig에서 한 번만 등록한다.
보호 범위는 `/users/me`와 그 하위 경로이며 회원가입·로그인·로그아웃과 다른 모듈의 경로는 인증 검증에서 제외한다.
인증 BusinessException은 HandlerExceptionResolver로 기존 ErrorResponse와 401에 연결하고 Controller 진입 전에 체인을 종료한다.
시스템 오류를 인증 실패로 바꾸거나 하위 체인의 예외를 중복 처리하지 않는다. 인증 필터·세션 검증·Resolver는 계정 Repository를 호출하지 않는다.
요청 속성만 사용하고 전역 사용자 변수나 ThreadLocal 인증 상태는 추가하지 않는다.

단위 테스트로 Cookie 추출, 성공 시 인증 속성 설정·체인 진행, 미인증/만료/탈퇴로 무효화된 세션의 401·체인 중단, 공개 경로 우회와 요청당 검증 한 번 호출을 확인한다.
실제 FilterChain을 포함한 통합 테스트로 등록 누락·중복 실행, 응답 오류 형식, 요청 간 사용자 정보 혼입 방지와 인증용 SQL 조회 0회를 검증한다.
아직 없는 본인 API 대신 테스트 구성에만 검증용 Controller를 두며 프로덕션에 임시 엔드포인트를 만들지 않는다.

완료 조건: 보호 경로는 필터에서 인증되고, 성공한 요청에만 인증 결과가 저장되며 공개 경로는 그대로 통과한다.

### Commit

- `feat: 세션 인증 필터 및 요청 인증 결과 저장 구현`

## SUB-TASK-007. Presentation — 인증된 사용자 인자 주입

### 참고 문서

D3, A7, A11, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/presentation/auth/CurrentUser.java`
- `src/main/java/com/ecommerce/project/user/internal/presentation/auth/CurrentUserArgumentResolver.java`
- `src/main/java/com/ecommerce/project/user/internal/config/UserWebConfig.java`
- `src/test/java/com/ecommerce/project/user/internal/presentation/auth/CurrentUserArgumentResolverTest.java`
- `src/test/java/com/ecommerce/project/user/CurrentUserArgumentResolverIntegrationTest.java`

### 자세한 설명

SUB-TASK-006에서 필터가 저장한 AuthenticatedUser를 Controller 인자로 전달하는 작업만 담당한다.
@CurrentUser 어노테이션과 CurrentUserArgumentResolver를 구현하고 UserWebConfig에 MVC 인자 해석기로 등록한다.
해당 어노테이션이 붙은 AuthenticatedUser 인자만 지원하고, 서버가 관리하는 요청 속성의 결과만 반환한다.
Cookie 파싱·세션 갱신·UseCase·Repository 재호출은 하지 않는다.
인증 결과가 없으면 기존 인증 실패 응답으로 처리하고 요청 파라미터·헤더의 userId로 대체하지 않는다.

단위 테스트로 지원하는 인자 형식, 저장된 사용자 반환, 인증 결과 누락과 잘못된 속성 타입 처리를 검증한다.
실제 MVC·필터·Resolver를 연결한 테스트 전용 Controller로 사용자 인자 주입과 검증 UseCase의 요청당 한 번 호출을 확인한다.
두 사용자 요청이 서로의 인증 정보를 받지 않는지도 검증한다.
UserWebConfig는 SUB-TASK-006에서 추가한 필터 등록을 유지한 채 인자 해석기만 추가한다.

완료 조건: Controller는 @CurrentUser 인자로 인증된 사용자를 받고, Resolver에서 세션을 다시 조회하거나 검증하지 않는다.

### Commit

- `feat: 인증된 사용자 Controller 인자 주입 구현`

## SUB-TASK-008. Presentation — 로그인 HTTP API와 Cookie 응답

### 참고 문서

D3, A7, A11, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/presentation/controller/AuthController.java`
- `src/main/java/com/ecommerce/project/user/internal/presentation/request/LoginUserReq.java`
- `src/main/java/com/ecommerce/project/user/internal/presentation/response/LoginUserRes.java`
- `src/main/java/com/ecommerce/project/user/internal/presentation/auth/UserSessionCookie.java`
- `src/main/java/com/ecommerce/project/user/internal/config/UserWebConfig.java`
- `src/test/java/com/ecommerce/project/user/LoginUserApiIntegrationTest.java`

### 자세한 설명

SUB-TASK-004의 로그인 유스케이스를 POST /auth/login에 연결하는 작업만 담당한다.
입력 검증 후 LoginUserReq를 Command로 변환하고 Result를 LoginUserRes로 변환한다.
Session ID는 JSON이 아닌 Set-Cookie로만 전달한다.
SUB-TASK-006에서 만든 Cookie 공통 처리에 발급·삭제 헤더 작성을 추가해 이후 로그아웃·탈퇴에서도 같은 이름·Path·보안 속성을 재사용한다.

정상 로그인 200, 입력 오류 400, 계정 미존재·탈퇴·비밀번호 불일치의 동일한 401 응답을 통합 테스트로 확인한다.
HTTPS 요청에서 HttpOnly·Secure·SameSite·Path와 Cache-Control: no-store를 검증한다.
원문 비밀번호·해시·Session ID가 JSON이나 로그에 포함되지 않는지도 확인한다.
Cookie 인증을 쓰는 상태 변경 User API는 기존 계획의 허용 Origin 검증과 SameSite=Strict를 적용한다.
Origin 없는 상태 변경 요청·다른 Origin·허용되지 않은 CORS 거부를 테스트하고 테스트 클라이언트는 허용 Origin을 명시한다.
만료 Cookie를 포함한 로그인도 인증 필터에서 차단되지 않고 새 세션을 발급받는지 검증한다.

완료 조건: 로그인 성공 시 안전한 Cookie가 발급되고, 실패 시 세션과 Cookie를 발급하지 않으며 인증 필터·Resolver와 역할이 겹치지 않는다.

### Commit

- `feat: 로그인 HTTP API 및 세션 Cookie 응답 구현`

## 최종 검증 조건

- [ ] 이메일·역할·비밀번호가 일치하는 ACTIVE 사용자만 새 Cookie 세션을 발급받는다.
- [ ] 실제 ConcurrentHashMap 저장소로 발급·갱신·정리 원자성을 검증하고 Clock 테스트로 30분/8시간 경계와 동시 로그아웃 시 재생성 방지를 검증한다.
- [ ] 인증 필터는 메모리 세션만 요청당 한 번 검증하며 계정 DB를 조회하지 않는다. Resolver는 요청 속성 결과만 전달한다.
- [ ] 세션 본 저장소와 사용자별 목록이 발급·만료·정리 시 일치하고 로그인은 사용자 잠금 안에서 계정을 다시 확인한 뒤 세션을 발급한다.
- [ ] 미인증 요청은 Controller 진입 전에 기존 ErrorResponse 형태의 401로 종료되며 공개 경로와 타 모듈은 인증 필터 적용 대상이 아니다.
- [ ] 재시작 후 세션 소실·인스턴스 간 비공유를 검증하고 로컬 메모리 저장 방식으로 USR-UC-001 문서를 갱신한다.
- [ ] 관련 단위·기술 연동·HTTP/계약 테스트 및 `./gradlew test build`가 통과한다. Docker/MySQL 미제공 등 실행 불가 조건은 실행기 결과로 보고하고 통과로 간주하지 않는다.
- [ ] 승인 후 Workspace → Implementation → Review → Publish 실행기의 검증으로 완료 여부를 확인한다.
