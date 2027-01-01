# 토스페이먼츠 결제 승인·조회 클라이언트 구현 계획

## 작업 정보

- task_id: TASK-001
- depends_on: []
- branch_name: v1/feat/pg-client-impl-task-001
- worktree: .worktree/01a2cbbc-3199-74f2-9d55-bbbdc107bbdf/task-001

## 목적

구매자가 토스 결제창에서 인증을 마친 뒤 서버에 결제 승인을 요청하면, 기존 결제 서비스가 토스페이먼츠에 승인 요청을 보내 실제 결과를 받도록 한다. 응답을 받지 못한 결제는 기존 복구·만료 서비스가 토스 조회 결과로 다시 확인할 수 있어야 한다.

예를 들어 저장된 결제의 금액이 15,000원이고 토스가 같은 결제 키·주문번호·금액의 `DONE`을 반환하면, 기존 서비스가 결제를 완료하고 재고 예약을 확정한다. 타임아웃만 발생한 경우에는 성공·실패를 만들어내지 않고 기존 `UNKNOWN` 처리로 넘긴다.

## 작업 범위

- 기존 `PgClient`의 승인, 결제 키 조회, PG 주문번호 조회 세 메서드를 `TossPgClientImpl`로 구현한다. 하나의 외부 연동을 완성하는 단일 PR로 묶는다.
- 외부 설정, HTTP 통신, 토스 응답 변환, 기술 오류 변환과 자동 테스트를 추가한다.
- 기존 결제 통합 테스트의 Mock 주입을 명시적으로 정비하고 테스트 서버 설정·수동 확인 절차를 문서화한다.
- 기존 `PgClient`, `PgApprovalReq`, `PgPaymentRes` 계약과 결제·주문·재고 상태 전이 및 트랜잭션 경계를 유지한다. DB 변경은 필요하지 않다.
- 이번 Task는 서버 측 승인·조회 연동이다. 결제창 UI, Webhook, 취소·환불 API, 실제 서버 배포는 별도 범위다. 실제 토스 테스트 결제 성공 여부는 자동 테스트 결과와 구분해서 보고한다.

## 확인한 현재 상태

- 현재 브랜치는 `v1/feat/pg-client-impl`이며 확인 시 작업 디렉터리는 깨끗하다.
- `src/main`에 `PgClient` 인터페이스만 있고 실제 구현 Bean이 없다.
- 기존 승인·복구·만료 Facade가 PG 호출 예외를 처리하고, PG 호출 전후의 DB 트랜잭션을 분리한다.
- 기존 `applyResult`는 응답의 결제 키·PG 주문번호·금액을 저장된 값과 대조한다.
- `PgClientTestConfiguration`은 현재 일반 `@Configuration`이며, 실제 Bean이 없을 때만 Mockito Mock을 등록한다. 실제 구현 추가 후에는 기존 테스트의 `reset(pg)` 및 `when(pg...)`가 실제 클라이언트에 적용되지 않도록 조치가 필요하다.

## 참고 문서

- D1: `.agents/infos/domain/payment.md`
- D2: `.agents/infos/domain/payment/aggregate-root.md`
- D3: `.agents/infos/domain/payment/internal-object.md`
- D4: `.agents/infos/domain/payment/usecase.md`
- A1: `.agents/infos/architecture/module/architecture-directory.md`
- A2: `.agents/infos/architecture/module/spring-modulith.md`
- A3: `.agents/infos/architecture/convention/infra/infra.md`
- A4: `.agents/infos/architecture/convention/infra/Client.md`
- A5: `.agents/infos/architecture/convention/infra/Request.md`
- A6: `.agents/infos/architecture/convention/infra/Response.md`
- A7: `.agents/infos/architecture/convention/config/config.md`
- A8: `.agents/infos/architecture/convention/config/Properties.md`
- A9: `.agents/infos/architecture/convention/config/Configuration.md`
- T1: `.agents/infos/testing/test.md`
- E1: [토스 코어 API](https://docs.tosspayments.com/reference), 2027-01-01 확인
- E2: [토스 인증·멱등키](https://docs.tosspayments.com/reference/using-api/authorization), 2027-01-01 확인
- E3: [토스 오류 코드](https://docs.tosspayments.com/reference/error-codes), 2027-01-01 확인
- E4: [결제 흐름과 테스트 인증](https://docs.tosspayments.com/guides/v2/get-started/payment-flow), 2027-01-01 확인

## SUB-TASK-001. 테스트 가능한 토스 연결 설정과 Bean 구성

### 참고 문서

A1, A2, A7, A8, A9, T1, E2

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/config/TossPgProperties.java` (신규)
- `src/main/java/com/ecommerce/project/payment/internal/config/TossPgConfig.java` (신규)
- `src/main/resources/application.yaml`
- `src/test/java/com/ecommerce/project/payment/internal/config/TossPgConfigTest.java` (신규)

### 자세한 설명

1. 설정 바인딩·검증 테스트를 먼저 작성한다. `payment.toss` 접두사 아래 base URL, secret key, 연결 제한 시간, 응답 제한 시간을 불변 Properties로 묶는다. 사용처에 `@Value`나 직접 환경변수 조회를 추가하지 않는다.
2. 기본 URL은 `https://api.tosspayments.com`, 연결 제한 시간은 3초, 응답 제한 시간은 10초로 두고 설정으로 바꿀 수 있게 한다. 이는 프로젝트의 초기 선택값이며 토스의 보장 시간이 아니다. 기간은 양수여야 하며, 무한 대기 설정을 허용하지 않는다.
3. 시크릿 키는 `TOSS_PAYMENTS_SECRET_KEY` 환경변수로 받는다. 실제 키나 공용 기본 키를 저장소에 넣지 않는다. 실제 클라이언트를 구성할 때 키가 비어 있으면 값 자체를 출력하지 않는 설정 오류로 기동을 중단한다. Properties의 자동 `toString()`에도 키가 포함되지 않게 한다.
4. 모듈 전용 Config가 Spring `RestClient`와 JDK HTTP 요청 팩토리를 사용해 클라이언트를 조립한다. 기존 의존성으로 구현하며 불필요한 HTTP 라이브러리를 추가하지 않는다. 연결·응답 제한 시간과 리다이렉트 비활성화를 명시한다.
5. 로컬 대체 서버를 위해 base URL을 주입할 수 있게 한다. 실제 토스 접속은 HTTPS 기본 URL을 사용한다. `TossPgClientImpl`은 Config에서 한 번만 Bean으로 등록한다.
6. HTTP 계층의 자동 재시도는 추가하지 않는다. 승인 재요청 여부는 기존 Application 복구 흐름에서 결정하며, 멱등키를 새로 만들지 않는다.

### Commit

- `feat: 토스 PG 연결 설정과 HTTP 클라이언트 구성 추가`

## SUB-TASK-002. 승인·조회 HTTP 계약과 응답·오류 변환

### 참고 문서

D1, D2, D3, D4, A3, A4, A5, A6, T1, E1, E2, E3

### 변경 대상

- `src/main/java/com/ecommerce/project/payment/internal/infra/client/TossPgClientImpl.java` (신규)
- `src/main/java/com/ecommerce/project/payment/internal/infra/client/PgClientException.java` (신규)
- `src/main/java/com/ecommerce/project/payment/internal/infra/request/TossApprovalReq.java` (신규)
- `src/main/java/com/ecommerce/project/payment/internal/infra/response/TossPaymentRes.java` (신규)
- `src/main/java/com/ecommerce/project/payment/internal/infra/response/TossErrorRes.java` (신규)
- `src/test/java/com/ecommerce/project/payment/internal/infra/client/TossPgClientImplTest.java` (신규)

### 자세한 설명

먼저 로컬 HTTP 대체 서버로 요청과 반환값을 검증하는 실패 테스트를 작성한 뒤 구현한다. 테스트 서버는 JDK `HttpServer` 등 기존 환경으로 실행할 수 있는 도구를 사용한다. DB와 실제 토스 키는 필요하지 않다.

| 기존 메서드 | 토스 요청 | 전달 내용 |
| --- | --- | --- |
| `approve` | `POST /v1/payments/confirm` | JSON에 `paymentKey`, `orderId`, `amount`만 포함하고 기존 `idempotencyKey`를 `Idempotency-Key` 헤더로 전달 |
| `findByPaymentKey` | `GET /v1/payments/{paymentKey}` | 주어진 결제 키를 하나의 경로 변수로 전달 |
| `findByOrderId` | `GET /v1/payments/orders/{orderId}` | 로컬 숫자 주문 ID가 아닌 주어진 `pgOrderId` 전달 |

모든 요청은 시크릿 키 뒤에 콜론을 붙여 Base64로 변환한 Basic 인증을 사용한다. POST에 JSON Content-Type을 지정한다. 식별자는 URL 경로 변수로 인코딩하고 직접 URL 문자열에 이어 붙이지 않는다. 멱등키는 헤더로만 보내며 요청 본문에 내부 필드명이 섞이지 않게 한다.

토스 응답 전용 DTO의 `paymentKey`, `orderId`, `totalAmount`, `status`를 기존 `PgPaymentRes`로 변환한다. 응답에 추가 필드가 있어도 필요한 필드를 읽을 수 있어야 한다. 실제 응답의 식별자·금액을 그대로 전달하여 Application의 정합성 비교가 동작하게 한다. 요청값으로 응답 누락을 메우지 않는다. 금액은 필수 정수값으로 읽고 누락·소수·범위 초과 값을 0이나 잘린 정수로 바꾸지 않는다.

| 토스 상태 | `PgPaymentRes.Status` | 의미 |
| --- | --- | --- |
| `DONE` | `SUCCESS` | 승인 완료 |
| `ABORTED` | `FINAL_FAILURE` | 토스 Payment 객체로 승인 최종 실패 확인 |
| `EXPIRED` | `EXPIRED` | 토스 Payment 객체로 만료 확인 |
| `READY`, `IN_PROGRESS`, `WAITING_FOR_DEPOSIT` | `IN_PROGRESS` | 아직 성공·최종 실패로 확정하지 않음 |
| `CANCELED`, `PARTIAL_CANCELED`, 새로운 비어 있지 않은 상태 | `UNKNOWN` | 현재 승인 도메인에서 지원하지 않는 상태이므로 임의의 취소·환불 전이를 만들지 않음 |

`rawStatus`에는 토스가 반환한 상태를 보존한다. 빈 응답, 깨진 JSON, 필수 필드 누락은 프로토콜 오류 예외로 처리한다. HTTP 오류·통신 장애도 `PgClientException`으로 변환하며 임의의 `FINAL_FAILURE`나 `EXPIRED` 응답을 만들지 않는다. 따라서 인증 실패·404·조회 실패만으로 주문을 취소하거나 예약을 해제하지 않는다.

오류 예외는 HTTP 상태와 정제된 PG 오류 코드 및 고정된 설명을 제공할 수 있지만, 인증 헤더·시크릿·응답 원문·PG 오류 메시지를 포함하지 않는다. 원래 HTTP 예외를 그대로 외부로 전달하거나 민감한 본문을 포함한 cause를 남기지 않는다. 로깅은 기존 Application 흐름에 맡긴다.

다음을 검증한다.

- 승인 HTTP Method, URL, Basic 인증, 멱등키, 정확한 JSON 필드와 금액, 각 조회 URL 및 경로 변수 인코딩.
- 세 메서드 모두 정상 응답을 같은 계약으로 변환하며 추가 필드는 허용.
- 모든 상태 매핑 및 원문 상태 보존. 다른 결제 키·주문번호·금액을 요청값으로 덮어쓰지 않음.
- 필수 필드 누락, 빈 본문, 잘못된 JSON, 금액 누락·소수·범위 초과.
- 400 `ALREADY_PROCESSED_PAYMENT`, 401/403 인증·권한 오류, 404 `NOT_FOUND_PAYMENT`, 409 `IDEMPOTENT_REQUEST_PROCESSING`, 429, 5xx 및 비JSON 오류 본문이 최종 결제 실패로 변환되지 않음.
- 응답 지연·연결 단절·연결 실패에서 설정된 제한 시간 또는 통신 예외를 처리하고 자동 승인 재시도를 하지 않음. 지연 테스트는 latch와 제한 시간으로 종료하며 무제한 sleep을 사용하지 않음.
- 예외 메시지·cause·설정 객체 문자열에 테스트용 비밀값과 인증 헤더·원문 본문이 남지 않음.

### Commit

- `feat: 토스 결제 승인과 조회 클라이언트 구현`

## SUB-TASK-003. 기존 결제 회귀 검증과 테스트 서버 사용 안내

### 참고 문서

D4, T1, E1, E2, E4

### 변경 대상

- `src/test/java/com/ecommerce/project/payment/PgClientTestConfiguration.java` (기존 자동 스캔 Mock 구성 제거 또는 명시적인 테스트 전용 구성으로 교체)
- `src/test/java/com/ecommerce/project/support/MySqlSpringBootTest.java`
- `src/test/java/com/ecommerce/project/support/H2SpringBootTest.java` (전체 컨텍스트 사용 경로에 필요한 경우)
- `src/test/resources/application.yaml`
- `src/test/java/com/ecommerce/project/payment/internal/application/ApprovePaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/RecoverPaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/internal/application/ExpirePaymentUseCaseTest.java`
- `src/test/java/com/ecommerce/project/payment/internal/config/TossPgConfigTest.java`
- `README.md`

### 자세한 설명

1. 공통 전체 컨텍스트 테스트에서 `@MockitoBean(types = PgClient.class)` 등 명시적 Bean 교체를 사용하여 실제 클라이언트가 자동 테스트 중 토스에 접속하지 않도록 한다. 기존 `@ConditionalOnMissingBean` 기반의 전역 Mock 등록에 의존하지 않는다. 독립 SpringJUnitConfig 테스트에 이미 명시된 Mock은 유지한다.
2. 컨텍스트가 Properties를 바인딩할 때 필요한 가짜 시크릿 값은 테스트 리소스에만 둔다. 구성 테스트는 별도의 격리된 컨텍스트에서 실제 Bean 등록과 키 누락 시 실패를 확인한다. 실제 키 없이도 전체 자동 테스트를 실행할 수 있어야 한다.
3. 실제 구현 Bean이 하나로 구성되는지, 기존 승인·복구·만료 서비스가 주입받을 수 있는지 확인한다. 기존 실패 테스트를 고치기 위해 운영 클라이언트를 테스트 Mock으로 대체하는 기본 실행 설정을 추가하지 않는다.
4. 기존 Application 테스트를 확인하고 누락된 경우에만 클라이언트 통신 예외 발생 시 승인 `UNKNOWN`, 복구 결과 보류, 만료 상태 유지·재고 예약 보존의 관찰 가능한 동작을 보강한다. 이미 존재하는 테스트와 동일한 검증을 복제하지 않는다.
5. README에 환경변수 이름과 연결 시간 설정, 키를 저장소에 넣지 않는 실행 예시를 추가한다. 테스트 서버는 API 개별 연동 테스트 시크릿 키 `test_sk`를 사용한다. 공식 문서상 주문번호 조회는 `test_gsk`/`live_gsk`로 호출할 수 없다는 제약을 명시한다.
6. 수동 확인 절차에는 먼저 로컬 Payment를 생성하여 받은 `pgOrderId`·금액으로 토스 테스트 결제창을 요청하고, 인증 후 받은 `paymentKey`로 기존 승인 API를 호출하는 순서를 적는다. 임의의 문자열을 paymentKey로 만들어 실제 승인 성공을 검증했다고 기록하지 않는다. 실제 키·테스트 인증 결과가 없는 현재 단계에서는 이 절차를 미실행으로 표시한다.
7. 구현 중 관련 HTTP·설정 테스트와 기존 결제 테스트를 실행한다. 최종 전체 테스트·빌드 및 판정은 Review 실행기에 맡기고 그 결과를 보고한다. Docker/MySQL 등 실행 환경 부족으로 실패하면 테스트를 생략해 통과로 처리하지 않고 실패 원인을 기록한다.

### Commit

- `test: 토스 클라이언트 주입과 결제 회귀 검증 정비`
- `docs: 토스 테스트 환경 설정과 결제 확인 절차 추가`

## 최종 검증 조건

- 실제 토스 클라이언트 Bean이 등록되며 환경변수로 키를 제공할 수 있다. 필수 설정 누락은 비밀값 출력 없이 탐지한다.
- 승인과 두 가지 조회의 Method·경로·인증·본문·멱등키 및 응답 변환을 로컬 HTTP 서버로 검증한다.
- 네트워크 장애·인증 오류·조회 실패를 근거로 결제를 성공·최종 실패·만료로 꾸미지 않는다.
- 결제 키·주문번호·금액 일치 여부는 기존 Application이 계속 판단하며 PG 통신을 DB 트랜잭션 안으로 옮기지 않는다.
- 자동 테스트는 실제 키와 토스 네트워크 호출 없이 실행되며 기존 결제 통합 테스트가 명시적으로 Mock을 사용한다.
- Review 실행기의 전체 테스트와 빌드가 PASS이고, 실제 토스 테스트 결제의 실행 여부는 별도로 기록한다.
- 외부 테스트 서버에 배포한 것으로 보고하지 않으며, 이 Task의 완료와 서버 배포 완료를 구분한다.
