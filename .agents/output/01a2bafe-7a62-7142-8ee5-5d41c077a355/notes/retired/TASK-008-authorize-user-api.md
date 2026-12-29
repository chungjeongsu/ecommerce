# 사용자 권한 확인 공개 API 구현 계획

## 작업 정보

- task_id: TASK-008
- depends_on: [TASK-007]
- branch_name: main-task-008
- worktree: .worktree/01a2bafe-7a62-7142-8ee5-5d41c077a355/task-008

## 목적

다른 모듈이 User 내부 모델에 의존하지 않고 ACTIVE 구매자·판매자 자격을 확인할 수 있게 한다.

## 작업 범위

- 입력: `userId`, `requiredRole(BUYER|SELLER)`; 출력: `authorized`.
- 적용 규칙: USR-UC-028~031. 사용자 미존재·탈퇴·역할 불일치는 false.
- HTTP 엔드포인트는 만들지 않는다. 기존 UserApi.authorizeSeller 계약과 Product·Inventory 호출부는 유지한다.
- 이 API는 서버 간 역할·상태 확인 계약이다. HTTP 요청자의 신원 검증은 세션 인증, 상품·주문 소유권 비교는 해당 소유 모듈의 책임이다.
- Order·Payment·Settlement의 내부 조회나 아직 없는 기능은 구현하지 않는다.

## 공통 구현 기준

- 이 계획은 승인 전 초안이다. 구현·Git 작업·승인 DB 변경은 수행하지 않는다.
- Task는 API별 PR, Sub-Task는 계층 책임별 Commit 단위다. 각 계층 Commit 안에서 실패 테스트 → 구현 → 리팩터링 순서로 진행한다.
- 전체 정책·의존성·기존 JPA 모델 유지 제안은 같은 디렉터리의 `README.md`를 함께 검토한다.
- 변경 대상은 저장소 상대 경로이며, 기존 구현이 충분한 경우 중복 코드·의미 없는 커밋을 만들지 않는다.

## 참고 문서

- D1: `.agents/infos/domain/user/aggregate-root.md`
- D3: `.agents/infos/domain/user/usecase.md`
- A2: `.agents/infos/architecture/module/spring-modulith.md`
- A4: `.agents/infos/architecture/convention/persist/Repository.md`
- A5: `.agents/infos/architecture/convention/application/application.md`
- A6: `.agents/infos/architecture/convention/application/UseCaseImpl.md`
- A10: `.agents/infos/architecture/convention/api/Contract.md`
- A11: `.agents/infos/architecture/exception.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. API — 단일 행위 공개 계약

### 참고 문서

D3, A2, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/api/AuthorizeUserApi.java`
- `src/main/java/com/ecommerce/project/user/api/request/AuthorizeUserReq.java`
- `src/main/java/com/ecommerce/project/user/api/response/AuthorizeUserRes.java`
- `src/test/java/com/ecommerce/project/user/AuthorizeUserApiContractTest.java`

### 자세한 설명

공개 API 입력에 내부 UserRole을 직접 노출하지 않고 Req 안의 공개 Role enum으로 BUYER/SELLER를 정의한다. userId 양수·역할 필수 등 계약을 검증하고 최소 boolean 응답을 제공한다. 잘못된 신규 계약 입력은 IllegalArgumentException 또는 Bean Validation 계약으로 명확히 구분하고, 정상 형식의 미존재/탈퇴/역할 불일치는 false로 응답한다. HTTP DTO·Entity·Repository·Command/Result를 공개 타입으로 재사용하지 않는다.

### Commit

- `feat: 사용자 권한 확인 공개 API 계약 정의`

## SUB-TASK-002. Application — 권한 확인 유스케이스와 API 구현

### 참고 문서

D1, D3, A4, A5, A6, A11, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/application/usecase/AuthorizeUserUseCase.java`
- `src/main/java/com/ecommerce/project/user/internal/application/command/AuthorizeUserCommand.java`
- `src/main/java/com/ecommerce/project/user/internal/application/result/AuthorizeUserResult.java`
- `src/main/java/com/ecommerce/project/user/internal/application/AuthorizeUserUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/user/internal/application/AuthorizeUserApiImpl.java`
- `src/test/java/com/ecommerce/project/user/internal/application/AuthorizeUserUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/user/internal/application/AuthorizeUserApiImplTest.java`

### 자세한 설명

공개 Req → 내부 Command → UseCase → Result → 공개 Res로 변환한다. 조회는 기존 findById를 사용하고 최신 DB 상태와 역할을 대조한다. 세션 발급·임의 사용자 인증 기능을 이 계약에 섞지 않는다. DB 트랜잭션은 readOnly UseCaseImpl 한 곳이 소유하며 외부 모듈의 소유권 검증을 대행하지 않는다. 활성 구매자/판매자·반대 역할·탈퇴·미존재를 검증한다.

### Commit

- `feat: 사용자 역할 상태 권한 확인 구현`

## SUB-TASK-003. Application — 기존 판매자 계약 호환과 경계 회귀 검증

### 참고 문서

D3, A2, A10, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/application/UserApiImpl.java`
- `src/main/java/com/ecommerce/project/user/api/UserApi.java`
- `src/test/java/com/ecommerce/project/user/internal/application/UserApiImplTest.java`
- `src/test/java/com/ecommerce/project/user/UserModuleBoundaryTest.java`
- `src/test/java/com/ecommerce/project/product/`
- `src/test/java/com/ecommerce/project/inventory/`

### 자세한 설명

기존 UserApi.authorizeSeller는 서명을 유지한 어댑터로 남기고 새 권한 확인 UseCase의 SELLER 판단에 위임한다. 기존 null/없는 ID 입력의 false 반환도 유지한다. 같은 검증을 두 구현에 복제하지 않는다. 기존 Product·Inventory 판매자 권한 테스트를 실행해 동작 호환을 확인하고 신규 API 사용 예가 user.api 패키지만으로 컴파일·호출되는 계약 테스트를 작성한다. 다른 모듈이 user.internal을 참조하지 않는지 경계를 확인한다. 이번 Task에서 Product·Inventory HTTP 입력 계약은 변경하지 않는다.

### Commit

- `refactor: 판매자 권한 API 호환 위임 및 모듈 경계 검증`

## 최종 검증 조건

- [ ] 외부 모듈이 공개 계약만으로 구매자·판매자의 최신 상태를 확인할 수 있다.
- [ ] 탈퇴/미존재/역할 불일치는 false이며 기존 authorizeSeller 호출과 테스트가 유지된다.
- [ ] 공개 계약이 내부 타입을 노출하지 않고 불필요한 HTTP 엔드포인트를 추가하지 않는다.
- [ ] 관련 단위·기술 연동·HTTP/계약 테스트 및 `./gradlew test build`가 통과한다. Docker/MySQL 미제공 등 실행 불가 조건은 실행기 결과로 보고하고 통과로 간주하지 않는다.
- [ ] 승인 후 Workspace → Implementation → Review → Publish 실행기의 검증으로 완료 여부를 확인한다.
