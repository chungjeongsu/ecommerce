# 구매자·판매자 권한 API 중복 정리 구현 계획

## 작업 정보

- task_id: TASK-000
- depends_on: []
- branch_name: v1/feat/user-api-task-000
- worktree: .worktree/01a2bafe-7a62-7142-8ee5-5d41c077a355/task-000

## 목적

Order와 Payment가 구매자 자격 확인을 같은 API에 요청하고, Product와 Inventory가 판매자 자격 확인을 같은 API에 요청하도록 통일한다.
현재 UserApi.authorizeBuyer()와 AuthorizeBuyerApi.execute()는 같은 DB 조회·BUYER/ACTIVE 검증을 별도로 구현하고 있다.
예를 들어 userId=10이 활성 구매자이면 Order와 Payment는 모두 AuthorizeBuyerApi.execute(new AuthorizeBuyerReq(10L))로 authorized=true를 받는다.
판매자 확인은 AuthorizeSellerApi.execute(new AuthorizeSellerReq(10L))를 사용한다.

## 작업 범위

- 기준 코드: 최신 main을 반영한 v1/feat/user-api, 분석 시 HEAD 4e7d49b.
- 기존 AuthorizeBuyerApi와 Request·Response를 유지한다.
- AuthorizeSellerApi와 구현체를 추가하되 기존 AuthorizeSellerReq/Res를 재사용한다.
- Order의 구매자 확인은 AuthorizeBuyerApi로 옮긴다. Payment는 이미 사용하는 AuthorizeBuyerApi를 유지한다.
- Product·Inventory의 판매자 확인은 AuthorizeSellerApi로 옮긴다.
- 호출부·테스트가 전환된 뒤 UserApi.java와 UserApiImpl.java를 삭제한다. 호환 어댑터나 새 AuthorizeUserApi를 추가하지 않는다.
- 역할·상태 정책과 HTTP API·입출력·에러 응답은 변경하지 않는다.
- 사용자 ID로 자격을 확인하는 모듈 공개 API다. 로그인 세션 인증과 리소스 소유권 검증을 대신하지 않는다.
- 도메인·DB 스키마 변경, 회원가입·세션 구현, REST Docs 작성은 이 Task에 포함하지 않는다.

## 실행 순서와 기존 계획 관계

사용자가 요청한 선행 정리 작업이다. 전체 승인 이후의 Orchestration에서는 TASK-000을 단독으로 Workspace → Implementation → Review → Publish까지 완료한 뒤 기존 User HTTP API 작업을 진행한다.
TASK-001~008과 같은 User API·테스트를 변경할 수 있으므로 이 Task와 병렬로 구현하지 않는다.
현재 승인 훅은 등록된 Task의 의존성 변경을 거부하므로 기존 Task의 depends_on과 승인 DB는 임의로 수정하지 않는다. TASK-000의 ID가 작다는 사실만으로 실행 순서가 자동 보장되는 것은 아니다.
기존 TASK-001의 실행기 선행 조건에 TASK-000을 강제 등록하려면 공식 계획 변경 지원이 필요하다. 그 전에는 위 순차 실행 조건을 지켜야 하며 선행 정리 전의 다른 Task 실행을 승인한 것으로 해석하지 않는다.

기존 TASK-008은 오래된 코드에서 구매자 API가 없다고 가정한 계획이다. 이번 Task가 추가된 뒤에도 새 AuthorizeUserApi를 다시 만드는 계획으로 실행하지 않는다. 최신 main 기준으로 후속 계획을 재검토하고 기존 TASK-008의 대체·제외를 공식 절차로 반영하기 전에는 전체 승인을 요청하지 않는다.
기존 TASK-001 등의 UserApi 참조도 정리된 API를 사용하도록 후속 계획 재검토 대상이다. 이번 작업에서는 이미 승인한 계획 파일·승인 상태를 변경하지 않는다.

## 권한 확인 결과

| 입력 및 계정 상태 | 구매자 API | 판매자 API |
|---|---|---|
| ACTIVE BUYER | true | false |
| ACTIVE SELLER | false | true |
| WITHDRAWN BUYER 또는 SELLER | false | false |
| 존재하지 않는 사용자 | false | false |
| 요청 또는 userId가 null | false, DB 조회 안 함 | false, DB 조회 안 함 |

기존 false 응답 계약을 유지하며 새로운 입력 오류 예외나 양수 검증 정책을 추가하지 않는다. DB 장애를 false로 숨기지 않는다.

## 참고 문서

- D1: `.agents/infos/domain/user/aggregate-root.md`
- D2: `.agents/infos/domain/user/usecase.md`
- A1: `.agents/infos/architecture/convention/api/Contract.md`
- A2: `.agents/infos/architecture/convention/api/Request.md`
- A3: `.agents/infos/architecture/convention/api/Response.md`
- A4: `.agents/infos/architecture/convention/application/ApiImpl.md`
- A5: `.agents/infos/architecture/module/spring-modulith.md`
- A6: `.agents/infos/architecture/convention/persist/Repository.md`
- T1: `.agents/infos/testing/test.md`

## SUB-TASK-001. API — 구매자·판매자 단일 행위 계약 통일

### 참고 문서

D2, A1, A2, A3, A5, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/api/AuthorizeBuyerApi.java`
- `src/main/java/com/ecommerce/project/user/api/AuthorizeSellerApi.java`
- `src/main/java/com/ecommerce/project/user/api/request/AuthorizeBuyerReq.java`
- `src/main/java/com/ecommerce/project/user/api/response/AuthorizeBuyerRes.java`
- `src/main/java/com/ecommerce/project/user/api/request/AuthorizeSellerReq.java`
- `src/main/java/com/ecommerce/project/user/api/response/AuthorizeSellerRes.java`
- `src/test/java/com/ecommerce/project/user/UserAuthorizationApiContractTest.java`

### 자세한 설명

기존 AuthorizeBuyerApi.execute(AuthorizeBuyerReq)를 유지하고 같은 형태의 AuthorizeSellerApi.execute(AuthorizeSellerReq)를 추가한다.
입력은 기존 Request의 userId, 출력은 기존 Response의 authorized만 사용한다. 이메일·비밀번호·User Entity·내부 UserRole 타입을 공개 계약에 추가하지 않는다.
이 단계에서는 UserApi를 삭제하지 않아 기존 호출부가 컴파일되도록 한다.
공개 타입만으로 두 API를 호출하는 계약 테스트로 입력/출력과 null 요청의 false 정책을 명세한다. API 인터페이스에 DB 조회나 상태 검사 구현을 넣지 않는다.

### Commit

- `feat: 구매자 판매자 권한 확인 API 계약 통일`

## SUB-TASK-002. Application — 역할별 권한 구현을 한 곳씩 유지

### 참고 문서

D1, D2, A4, A6, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/internal/application/AuthorizeBuyerApiImpl.java`
- `src/main/java/com/ecommerce/project/user/internal/application/AuthorizeSellerApiImpl.java`
- `src/test/java/com/ecommerce/project/user/internal/application/AuthorizeBuyerApiImplTest.java`
- `src/test/java/com/ecommerce/project/user/internal/application/AuthorizeSellerApiImplTest.java`

### 자세한 설명

구매자 검증은 기존 AuthorizeBuyerApiImpl에 유지하고 판매자 검증은 새 AuthorizeSellerApiImpl로 옮긴다.
각 구현은 요청/ID null이면 DB 없이 false, 그 외에는 기존 UserRepository.findById로 조회해 요구 역할과 ACTIVE를 확인한다.
최종적으로 구매자 검증 구현은 하나, 판매자 검증 구현은 하나만 남긴다. 이 단계에서 아직 남아 있는 UserApiImpl은 SUB-TASK-004에서 제거한다.
별도의 공통 UseCase/Command/Result나 범용 역할 인자를 형식적으로 추가하지 않는다. 트랜잭션이 필요하면 해당 ApiImpl이 읽기 전용 경계를 소유한다.
각 역할에 대해 활성 동일 역할·반대 역할·탈퇴·미존재·null 입력을 검증한다. null 입력 시 Repository 미호출과 DB 장애가 false로 변환되지 않는 동작도 확인한다.

### Commit

- `refactor: 구매자 판매자 권한 검증 구현 분리`

## SUB-TASK-003. Application — 호출 모듈과 테스트의 의존 API 전환

### 참고 문서

D2, A1, A4, A5, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/application/CloseInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/CreateInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/ResumeInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/UpdateInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/order/internal/application/CancelOrderUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/order/internal/application/CreateOrderUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/order/internal/application/GetPayableOrderApiImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/AddOptionUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/AddOptionValueUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/AddVariantUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/ChangeProductStatusUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/ChangeVariantStatusUseCaseFacade.java`
- `src/main/java/com/ecommerce/project/product/internal/application/ChangeVariantStatusUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/CreateProductUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/DeleteOptionUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/DeleteOptionValueUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/RenameOptionUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/RenameOptionValueUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/UpdateProductUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/product/internal/application/UpdateVariantPriceUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/inventory/ConfirmInventoryReservationApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/inventory/ReleaseInventoryReservationApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/CloseInventoryUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/CreateInventoryUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/ResumeInventoryUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/UpdateInventoryUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/order/internal/application/CancelOrderUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/order/internal/application/CreateOrderUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/order/internal/application/GetPayableOrderApiImplTest.java`
- `src/test/java/com/ecommerce/project/product/internal/application/AddOptionUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/product/internal/application/AddOptionValueUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/product/internal/application/AddVariantUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/product/internal/application/ChangeProductStatusUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/product/internal/application/ChangeVariantStatusUseCaseFacadeTest.java`
- `src/test/java/com/ecommerce/project/product/internal/application/ChangeVariantStatusUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/product/internal/application/CreateProductUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/product/internal/application/DeleteOptionUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/product/internal/application/DeleteOptionValueUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/product/internal/application/RenameOptionUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/product/internal/application/RenameOptionValueUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/product/internal/application/UpdateProductUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/product/internal/application/UpdateVariantPriceUseCaseImplTest.java`

### 자세한 설명

Order의 생성·취소·결제 대상 주문 확인에서 UserApi.authorizeBuyer를 AuthorizeBuyerApi.execute로 바꾼다.
Product·Inventory의 UserApi.authorizeSeller는 AuthorizeSellerApi.execute로 바꾸고 생성자·Facade·테스트 Mock 타입도 함께 전환한다.
Payment는 이미 AuthorizeBuyerApi를 사용하므로 기능 코드를 불필요하게 고치지 않고 기존 테스트로 호환을 확인한다.
생성자 의존성을 줄이는 것 외에 비즈니스 처리 순서, DB 잠금·트랜잭션 경계, 에러 코드, 반환값, 리소스 소유권 검사는 변경하지 않는다.
위 변경 대상은 현재 검색된 전체 UserApi 호출부와 해당 테스트다. 구현 시 다시 검색해 누락된 Fully Qualified 참조·MockBean·ReflectionTestUtils 설정까지 확인한다.
각 모듈의 기존 테스트를 대상별로 실행해 정상 자격은 기존과 같이 허용되고 미존재·탈퇴·반대 역할은 같은 오류 계약으로 거부되는지 검증한다.

### Commit

- `refactor: 주문 상품 재고의 사용자 권한 API 호출 통일`

## SUB-TASK-004. API·Application — 기존 통합 API 제거와 최종 회귀 검증

### 참고 문서

D2, A1, A4, A5, T1

### 변경 대상

- `src/main/java/com/ecommerce/project/user/api/UserApi.java`
- `src/main/java/com/ecommerce/project/user/internal/application/UserApiImpl.java`
- `src/test/java/com/ecommerce/project/user/internal/application/UserApiImplTest.java`
- `src/test/java/com/ecommerce/project/user/AuthorizeBuyerApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/user/AuthorizeSellerApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/order/OrderModuleBoundaryTest.java`

### 자세한 설명

SUB-TASK-003의 호출부 전환을 완료한 뒤 기존 UserApi와 UserApiImpl을 삭제한다. 역할별 API 테스트로 검증이 옮겨졌음을 확인하고 UserApiImplTest도 제거한다.
기존 AuthorizeBuyerApiIntegrationTest는 실제 AuthorizeBuyerApi를 주입해 실행하도록 바꾼다. 판매자 통합 테스트를 추가해 실제 MySQL 사용자 상태와 새 API Bean의 협력을 검증한다.
삭제와 테스트 이관은 하나의 커밋으로 묶어 존재하지 않는 인터페이스를 참조하는 중간 결과를 만들지 않는다.
`src/main/java`·`src/test/java`에 UserApi/UserApiImpl 참조가 남지 않고 다른 모듈의 user 참조가 user.api에 한정되는지 확인한다.
Order·Payment·Product·Inventory의 기존 관련 단위/통합 테스트와 전체 빌드로 반환 계약·오류 계약·Bean 주입 충돌·모듈 경계를 검증한다.
소유권 검사와 세션 인증은 기존대로 유지하고 이 Task에서 새로운 HTTP 엔드포인트나 일반화된 AuthorizeUserApi를 추가하지 않는다.

### Commit

- `refactor: 중복 UserApi 제거 및 권한 API 회귀 검증`

## 최종 검증 조건

- [ ] 구매자 확인은 AuthorizeBuyerApi, 판매자 확인은 AuthorizeSellerApi로 통일되고 UserApi/UserApiImpl이 제거된다.
- [ ] Order·Payment는 동일 구매자 API를, Product·Inventory는 동일 판매자 API를 사용한다.
- [ ] ACTIVE/역할/탈퇴/미존재/null 결과 표와 실제 DB 오류 전파를 지킨다.
- [ ] HTTP 요청·응답·에러 코드·소유권 검사·트랜잭션 순서의 기존 동작이 유지된다.
- [ ] 역할별 구현·계약·실제 DB 연동 테스트와 모듈 경계 테스트가 통과한다.
- [ ] `./gradlew test build`가 통과한다. MySQL/Docker 등 실행 불가 조건은 실행기 결과로 보고하고 통과로 간주하지 않는다.
- [ ] Workspace → Implementation → Review → Publish의 실행기 검증을 거쳐 완료 여부를 확인한다.

## 승인 범위

이 파일은 신규 선행 Task의 검토용 계획이다. 실제 구현·Git 작업·기존 승인 상태 변경은 하지 않는다.
TASK-000의 승인과 별도로 최신 main 기준의 후속 계획 재검토가 필요하며, 오래된 TASK-008 계획까지 자동 승인하는 것이 아니다.
