# 0. ecommerce 개인 프로젝트의 목적

도메인 중심 이커머스 시스템 개발을 통해 요구사항 구현에서 나타날 수 있는 <ins>***문제 해결 역량을 강화***</ins>하고, AI Agent 기반 프롬프트를 구축하여 <ins>***스스로의 설계·구현·검증 과정을 체계화***</ins>하기 위한 프로젝트.

# 1. 기술 스택

주 기술 스택은 애플리케이션의 핵심 구조와 구현에 사용하는 기술, 

보조 기술 스택은 개발·테스트·문서화·자동화를 지원하는 기술로 구분했습니다.

## 1-1. 주 기술 스택

| 주 기술 스택 | 설명 |
|---|---|
| <img src="https://cdn.simpleicons.org/openjdk" width="18" height="18"> Java 21 | 백엔드 애플리케이션 개발 |
| <img src="https://cdn.simpleicons.org/springboot" width="18" height="18"> Spring Boot 4.1.2 | 애플리케이션 프레임워크 |
| <img src="https://cdn.simpleicons.org/spring" width="18" height="18"> Spring Modulith | 도메인별 모듈 경계 및 의존성 관리 |
| <img src="https://cdn.simpleicons.org/hibernate" width="18" height="18"> Spring Data JPA | ORM 기반 영속성 관리 |
| <img src="https://cdn.simpleicons.org/mysql" width="18" height="18"> MySQL | 관계형 데이터베이스 |
| <img src="https://cdn.simpleicons.org/gradle" width="18" height="18"> Gradle | 빌드 및 의존성 관리 |

## 1-2. 보조 기술 스택

| 보조 기술 스택 | 설명 |
|---|---|
| <img src="https://cdn.simpleicons.org/flyway" width="18" height="18"> Flyway | 데이터베이스 스키마 및 마이그레이션 관리 |
| <img src="https://cdn.simpleicons.org/spring" width="18" height="18"> Spring REST Docs | 테스트 기반 REST API 문서화 |
| <img src="https://cdn.simpleicons.org/junit5" width="18" height="18"> JUnit 5 | 단위·통합 테스트 |
| <img src="https://cdn.simpleicons.org/openai" width="18" height="18"> Codex | AI Agent 기반 개발 자동화 및 TDD 워크플로 수행 |
| <img src="https://cdn.simpleicons.org/githubactions" width="18" height="18"> GitHub Actions | CI/CD 자동화 |

# 2. 도메인

| 도메인 | 주요 객체 | 책임 |
|---|---|---|
| **Product** | Product | 상품 기본 정보, 판매 상태, 옵션과 Variant 생명주기 관리 |
| | Option | 상품 옵션 이름과 옵션 값 관리 |
| | OptionValue | 옵션 값 이름 관리 및 사용 여부 판단 |
| | Variant | 옵션 조합별 가격과 판매 상태 관리 |
| **Inventory** | Inventory | Variant별 총 재고, 가용 재고, 예약 재고 관리 |
| | InventoryReservation | 주문별 재고 예약과 확정·해제 상태 관리 |
| **Order** | Order | 구매자, 주문 항목, 주문 금액, 주문 상태와 만료 관리 |
| | OrderItem | 주문 수량, 단가, 항목 금액 관리 |
| | ProductSnapshot | 주문 당시 상품명, 옵션, 가격 보존 |
| **Payment** | Payment | 주문 금액, PG 식별자, 멱등키와 결제 상태 관리 |
| **User** | User | 사용자 정보, 역할, 인증 정보와 탈퇴 상태 관리 |

# 3. 규칙(불변식)

규칙은 아래와 같은 구조로 설계하였습니다.

## 3-1. 규칙(불변식) 설계 기준1 - 규칙 종류 구분

| 규칙(불변식) 종류 | 설명 |
|---|---|
| 객체 불변식 | 객체 내부 속성이 만족해야하는 규칙 |
| 도메인 불변식 | Root Aggregate로 변경/관리되는 모든 도메인 내 객체들이 만족해야 하는 규칙 |
| 외부 불변식 | 도메인 간 협력에서 만족해야하는 규칙 유즈케이스라고도 부름 |

### 토스페이먼츠 서버 연동

서버 승인·결제 키 조회·PG 주문번호 조회를 지원한다. [코어 API](https://docs.tosspayments.com/reference)와 [인증 규칙](https://docs.tosspayments.com/reference/using-api/authorization)을 따른다. 결제창 UI, Webhook, 취소·환불, 배포는 포함하지 않는다.

실행 환경의 비밀 저장소 또는 셸에서 `TOSS_PAYMENTS_SECRET_KEY`를 주입한다. 키를 파일이나 명령 이력에 직접 적지 않는 Bash 예시:

```bash
read -rsp 'Toss secret key: ' TOSS_PAYMENTS_SECRET_KEY
export TOSS_PAYMENTS_SECRET_KEY
bash gradlew bootRun
unset TOSS_PAYMENTS_SECRET_KEY
```

테스트 서버에는 API 개별 연동 테스트 시크릿 키(`test_sk`로 시작)를 사용한다. 주문번호 조회는 `test_gsk`/`live_gsk` 키로 호출할 수 없다. 실제 키는 저장소에 보관하지 않는다. 키가 비어 있으면 기동에 실패한다.

| 환경변수 | 기본값 | 용도 |
| --- | --- | --- |
| `TOSS_PAYMENTS_BASE_URL` | `https://api.tosspayments.com` | 로컬 HTTP 대체 서버 또는 토스 주소 |
| `TOSS_PAYMENTS_CONNECT_TIMEOUT` | `3s` | 연결 제한 시간 |
| `TOSS_PAYMENTS_RESPONSE_TIMEOUT` | `10s` | 응답 제한 시간 |

제한 시간은 양수 밀리초 이상으로 설정한다. 리다이렉트 및 클라이언트 자동 승인 재시도는 하지 않는다. 응답을 확인할 수 없으면 기존 Application 복구 흐름이 판단한다.

수동 확인 순서:

1. 구매자로 로그인한 뒤 기존 Payment 생성 API를 호출한다.
2. 생성 응답의 `pgOrderId`와 금액으로 토스 테스트 결제창을 요청한다.
3. 테스트 인증을 완료한 뒤 받은 실제 `paymentKey`로 기존 결제 승인 API를 호출한다. 로컬 숫자 주문 ID를 PG 주문번호로 보내지 않는다.
4. 결제 DONE과 재고 예약 확정을 확인한다. 조회 결과의 결제 키·주문번호·금액도 확인한다.

현재 실제 키와 테스트 인증 결과가 없어 이 수동 절차는 미실행이다. 임의 paymentKey로 승인 성공을 검증한 것으로 간주하지 않는다. 외부 테스트 서버 배포도 수행하지 않았다.

자동 검증은 실제 키나 토스 접속 없이 실행한다:

```bash
bash gradlew test --tests '*TossPg*Test' --tests '*payment.internal.application.*Test'
bash gradlew test --tests 'com.ecommerce.project.payment.*IntegrationTest'
```

두 번째 명령의 MySQL 통합 테스트는 Docker가 필요하다. 전체 컨텍스트 테스트는 `@MockitoBean`으로 PgClient를 명시적으로 교체한다. 최종 전체 테스트와 빌드 판정은 Review 실행기에서 수행한다.
