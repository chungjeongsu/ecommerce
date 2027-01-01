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

# 4. CI와 Docker 이미지

`.github/workflows/pr-ci.yml`은 main 대상 PR의 생성·재개·커밋 추가·리뷰 준비 전환 시 기본 merge ref를 검증한다. 같은 PR의 새 실행은 이전 실행을 취소한다. `.github/workflows/main-ci.yml`은 main push(머지와 직접 push 포함)의 정확한 커밋을 다시 검증한다. main의 서로 다른 커밋 실행은 취소하지 않는다. 다른 브랜치 push와 main 이외 대상 PR에는 실행하지 않는다.

두 워크플로는 Ubuntu에서 Temurin Java 21과 Gradle Wrapper 9.3.1로 `clean build`를 실행한다. 컴파일·전체 단위/통합 테스트·실행 JAR 생성이 성공한 뒤 Docker 이미지를 빌드한다. Testcontainers가 `mysql:8.4`를 관리하므로 Docker가 필요하며 별도 MySQL service나 실제 PG 키를 요구하지 않는다. job 제한 시간은 30분이다. PR은 registry 로그인·push 없이 이미지 생성만 검증하며, main은 GHCR에 push한다. 빌드 실패 시 Docker 단계는 생략하고 CI 실패 상태를 유지한다.

`setup-java`의 Gradle 의존성 캐시와 `--build-cache`의 작업 결과 캐시를 사용한다. 캐시 가능한 테스트 작업 결과도 재사용될 수 있다. Docker는 BuildKit의 GitHub Actions 캐시(`scope=ecommerce`)를 저장·복원하며 JDK와 Buildx 바이너리 캐시는 action 기본 동작을 따른다. 캐시가 없는 최초 실행도 빌드·검증 후 캐시를 저장한다. 별도 설정 캐시 활성화나 원격 Gradle 캐시 서버는 추가하지 않는다. 단계별 시간은 Actions 실행 화면에서 확인한다.

실행 JAR은 `build/libs/app.jar`로 고정된다. Dockerfile은 이 파일만 복사하며 이미지에서 Gradle이나 테스트를 다시 실행하지 않는다. `.dockerignore`는 Dockerfile과 해당 JAR만 빌드 입력으로 허용한다. 이미지는 Java 21 JRE와 비루트 사용자 `10001:10001`을 사용한다. 실제 키와 런타임 환경변수는 이미지에 포함하지 않는다.

Gradle 실패 시 생성된 `build/reports/tests/test/`(HTML)와 `build/test-results/test/`(XML)을 Actions 실행의 artifact에서 확인할 수 있다. 보관 기간은 7일이며, 컴파일 실패 등으로 보고서가 없으면 업로드는 경고 처리된다. JAR, 이미지 정보 JSON, Docker build record는 artifact로 업로드하지 않는다.

main 이미지 이름은 소문자 저장소 경로를 사용한 `ghcr.io/<owner>/<repository>:sha-<전체 커밋 SHA>`다. SHA 태그는 출처 추적용이며 재실행 시 가리키는 이미지가 달라질 수 있다. 배포 대상을 고정할 때는 registry push 결과에서 받은 `ghcr.io/<owner>/<repository>@sha256:<digest>`를 사용한다. digest가 없거나 형식이 잘못되면 결과 출력 단계가 실패한다. 이미 push된 이미지를 자동 삭제하지 않는다.

main의 `Print image identity` 단계는 전체 SHA·태그·digest·이미지 참조·run ID·run attempt를 Bash로 실행 로그와 실행 요약에 출력한다. 로그와 요약은 GitHub 실행 기록의 보존 정책을 따르며 GHCR 이미지 보관 정책은 별개다. 같은 값 중 SHA·태그·digest·참조는 `build-and-publish` job 출력인 `commit_sha`, `image_tag`, `image_digest`, `image_ref`에도 연결한다. 추후 같은 워크플로의 배포 job에서 `needs: build-and-publish`와 `${{ needs.build-and-publish.outputs.image_ref }}`로 참조할 수 있다. job 출력은 파일 보관소가 아니며 JSON artifact는 만들지 않는다.

PR 권한은 `contents: read`, main 권한은 `contents: read`와 `packages: write`다. main은 기본 `GITHUB_TOKEN`으로 인증하며 별도 PAT는 요구하지 않는다. 저장소/조직 정책에서 package 쓰기를 허용해야 하고, 동일 이름의 기존 GHCR package가 있다면 저장소 접근이 연결되어 있어야 한다. 권한 오류는 CI 실패로 확인하며 워크플로가 정책을 변경하지 않는다.

로컬에서 Docker를 준비한 뒤 다음 명령을 각각 실행한다. Gradle 명령이 성공한 뒤 Docker 명령을 실행한다. MySQL 테스트를 제외하지 않는다.

```bash
bash gradlew clean build --no-daemon --build-cache --console=plain
```

```bash
docker build --pull -t ecommerce:ci-local .
```

로컬 Docker 명령은 로컬 캐시를 사용하며 GitHub Actions 캐시는 CI action에서 관리한다. 컨테이너 기동·헬스 체크, CD, 필수 검사/브랜치 보호, 이미지 정리 정책은 이번 범위에 포함되지 않는다. main 대상 PR 머지는 사람이 수행한다. 실제 PR 이벤트·이전 실행 취소·GHCR push·artifact 업로드와 캐시 저장/복원은 최초 GitHub 실행에서 확인해야 한다. 전체 테스트와 빌드의 최종 판정은 Review 실행기를 따른다.
