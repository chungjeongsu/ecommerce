# 주문 자동 만료 실행 진입점 구현 계획

## 작업 정보

- task_id: TASK-006
- depends_on: [TASK-005]
- branch_name: v1/feat/order-api-task-006
- worktree: .worktree/01a2a688-4551-7e82-bb96-3a90bdfe2e10/task-006

## 목적

주기적으로 만료 후보를 조회하여 주문별 만료 유스케이스를 실행한다.

## 작업 범위

ExpireOrdersUseCase와 이를 호출하는 Scheduler 하나를 구현한다. 개별 주문의 상태 전이는 TASK-005에 위임한다.

## 참고 문서

- D: `.agents/infos/domain/order/aggregate-root.md`, `.agents/infos/domain/order/usecase.md`, `.agents/infos/domain/inventory/usecase.md` (INV-UC-021~024), `.agents/infos/domain/payment/usecase.md`
- A: `.agents/infos/architecture/convention/application/application.md`, `.agents/infos/architecture/convention/presentation/EntryPoint.md`, `.agents/infos/architecture/convention/config/config.md`, `.agents/infos/architecture/convention/persist/persist.md`, `.agents/infos/architecture/exception.md`
- T: `.agents/infos/testing/test.md`
- BASE: `MAIN/order/internal/domain/Order.java`, `MAIN/order/internal/persist/OrderRepository.java`, `MAIN/inventory/api/ReleaseInventoryReservationApi.java`

## 의존 관계 및 충돌 관리

TASK-005의 ExpireOrderUseCase 및 Repository 변경 이후 수행한다. TASK-007은 Repository를 수정하지 않아 이 Task와 파일 충돌이 없다.

## SUB-TASK-001. Persist 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/persist/OrderRepository.java`
- `src/test/java/com/ecommerce/project/order/internal/persist/OrderRepositoryTest.java`

### 자세한 설명

READY이며 expiresAt <= 실행 시작 시각인 주문의 ID 목록을 한 번에 조회한다.
Order Entity와 items 전체를 로딩하지 않고 ID만 반환한다.
처리 순서를 일정하게 유지하도록 expiresAt, orderId 오름차순으로 정렬한다.
기존 idx_orders_status_expires_at을 활용한다.
저장소 테스트에서 READY 및 기한 조건에 맞는 ID만 반환되는지, 동일 기한의 여러 주문과 후보가 없는 경우를 검증한다.

### Commit

- `feat: 만료 주문 후보 ID 목록 조회 추가`

## SUB-TASK-002. Config 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/config/OrderProperties.java`
- `src/main/java/com/ecommerce/project/order/internal/config/OrderConfig.java`
- `src/main/java/com/ecommerce/project/ProjectApplication.java`
- `src/main/resources/application.yaml`

### 자세한 설명

ProjectApplication에 @EnableScheduling을 추가하여 애플리케이션 컨텍스트의 @Scheduled 처리를 활성화한다. 기존 @SpringBootApplication과 main 메서드는 유지한다. 주문 만료 Scheduler의 등록 여부는 order.expiration-scheduler.enabled로 별도 제어하고 테스트에서는 false로 비활성화할 수 있게 한다.

기존 주문 생성 설정에 만료 실행 활성 여부·fixed delay를 추가한다. 
모든 주문 설정은 최상위 `order:` 아래에 유지하고, 만료 스케줄 설정은 `order.expiration-scheduler` 아래에 모은다. 
다른 도메인 설정도 각 도메인 이름 아래에 정의하는 동일한 규칙을 따른다.

```yaml
order:
  expiration-duration: 30m
  expiration-scheduler:
    enabled: true
    fixed-delay: 60s
```

`OrderProperties`의 중첩 설정 객체로 스케줄 값을 바인딩한다. 
스케줄 주기와 활성 조건도 위 경로를 참조하며 별도의 최상위 `scheduler:` 또는 만료 설정 블록을 추가하지 않는다. 
중첩 설정의 바인딩·양수 검증·활성/비활성 테스트를 Config 변경과 함께 반영한다.

기본 enabled=true, fixed delay 60초는 이번 승인 계획의 제안값이다.
실행 주기는 양수로 검증한다.
 스케줄링 Bean 활성화와 테스트 비활성화가 가능하도록 구성한다.

### Commit

- `feat: 주문 만료 스케줄 설정 추가`

## SUB-TASK-003. Application 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/application/usecase/ExpireOrdersUseCase.java`
- `src/main/java/com/ecommerce/project/order/internal/application/ExpireOrdersUseCaseImpl.java`
- `src/test/java/com/ecommerce/project/order/internal/application/ExpireOrdersUseCaseImplTest.java`

### 자세한 설명

Clock에서 실행 시작 currentTime을 얻어 만료 후보 ID 목록을 한 번 조회한다.
트랜잭션 없는 조정 Bean이 조회된 ID 목록을 반복문으로 순회하며 별도 Bean의 ExpireOrderUseCase를 호출한다.
각 주문은 별도 트랜잭션에서 잠금·상태·기한·결제 조건을 다시 검증하고 만료를 처리한다.
성공·건너뜀·실패 여부와 관계없이 목록의 다음 ID를 처리한다.
개별 예외는 주문 식별자와 함께 기록한다. 한 주문의 실패가 다른 주문의 트랜잭션에 영향을 주지 않게 한다.
다음 Scheduler 실행에서는 후보 ID 목록을 다시 조회하므로 남아 있는 READY 주문을 다시 확인한다.
이번 실행 시작 이후 만료 시각에 도달한 주문은 다음 실행에서 조회한다.

단위 테스트에서 후보 조회가 실행당 한 번인지, 모든 후보가 순회되는지, 앞선 주문의 건너뜀·예외 후에도 후속 주문이 처리되는지, 후보 없음과 다음 실행의 재조회를 검증한다.

### Commit

- `feat: 만료 후보 순회 유스케이스 구현 및 검증`

## SUB-TASK-004. Presentation 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/presentation/scheduler/OrderExpirationScheduler.java`
- `src/test/java/com/ecommerce/project/order/OrderExpirationSchedulerIntegrationTest.java`

### 자세한 설명

Scheduler는 ExpireOrdersUseCase 호출과 기술적 예외 처리만 담당한다. 
실제 Spring 스케줄 활성/비활성 및 UseCase 연결을 조건 기반 대기로 확인한다. 
단순 호출만을 검증하는 중복 단위 테스트는 만들지 않는다. 
여러 인스턴스 중복 실행은 주문 잠금·재검증에 위임하며 기존 MySQL 만료 경합 테스트와 함께 검증한다.

### Commit

- `feat: 주문 자동 만료 스케줄 진입점 추가`

## 최종 검증 조건

- ProjectApplication의 @EnableScheduling으로 스케줄링이 활성화되고 order.expiration-scheduler.enabled에 따라 주문 만료 Scheduler의 등록 여부가 결정된다.
- 만료 스케줄 설정이 `order.expiration-scheduler` 아래에 모이고 실제 실행 설정과 일치한다.
- 실행 시작 시 만료 후보 ID 목록을 한 번 조회하고, 앞선 주문이 차단되거나 실패해도 모든 후속 후보를 순회한다.
- 개별 실패가 다른 후보 처리를 막지 않고 다음 실행에 재시도된다.
- 스케줄 설정 검증과 활성/비활성 및 실제 실행 연결을 검증한다.

## 공통 구현·검증 규칙

- 참조 경로와 변경 경로는 저장소 기준 상대 경로이다. 아래 Java 경로의 접두사 `MAIN`은 `src/main/java/com/ecommerce/project`, `TEST`는 `src/test/java/com/ecommerce/project`이다.
- D 문서의 규칙을 코드보다 우선 확인한다. Application은 Command → UseCase → Result, Presentation은 Request → Command 및 Result → Response 변환을 담당한다.
- 다른 모듈은 `api` 계약만 참조한다. 공개 DTO에 Entity·Repository·다른 모듈의 내부 enum을 노출하지 않는다.
- TDD로 실패하는 의미 있는 테스트부터 작성한다. 한국어 `@DisplayName`, given/when/then을 사용한다. 기존 도메인 객체·테스트를 재사용하고 광범위한 계층 재설계는 하지 않는다.
- MySQL 8.4 Testcontainers와 Flyway로 실제 잠금·커밋·롤백을 검증한다. H2 결과만으로 MySQL 동시성을 통과 처리하지 않는다.
- 각 Task에서 관련 테스트를 실행하고 `./gradlew build`를 검증한다. Java 21·Docker·의존성 다운로드 등 환경 문제로 실행하지 못하면 정확한 실패 사유를 보고하고 완료로 간주하지 않는다.
- 적용된 Flyway 파일 V1~V7을 수정하지 않는다. 필요성이 확인된 스키마 변경만 다음 미사용 버전으로 추가한다. 기존 주문/결제 조회 인덱스를 먼저 활용한다.
- 현재 작업 트리의 `gradlew`, `gradle/wrapper/gradle-wrapper.properties` 및 다른 세션 산출물 변경을 덮어쓰거나 이번 작업의 변경으로 포함하지 않는다.
- Task는 PR 단위, SUB-TASK는 커밋 단위이다. PR 대상은 `v1/feat/order-api`이며 `main` 대상 PR은 사람이 진행한다.
- 한 Task는 하나의 API/실행 진입점에 대한 PR이다. Sub-Task는 실제 변경이 필요한 계층별 커밋이며, 각 계층 테스트를 해당 Sub-Task에 함께 작성한다. 별도 테스트 전용 Sub-Task를 만들지 않는다. 기존 계층에 변경이 필요하지 않으면 형식적인 Sub-Task를 추가하지 않는다.
- Config는 필요한 경우 독립 Sub-Task로 분리한다. 공개 모듈 API의 계약은 API 계층, HTTP Controller와 Scheduler는 Presentation 계층으로 구분한다.

