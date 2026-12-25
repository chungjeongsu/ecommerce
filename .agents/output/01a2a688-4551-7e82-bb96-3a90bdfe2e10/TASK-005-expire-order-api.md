# 주문 만료 유스케이스 구현 계획

## 작업 정보

- task_id: TASK-005
- depends_on: [TASK-004]
- branch_name: v1/feat/order-api-task-005
- worktree: .worktree/01a2a688-4551-7e82-bb96-3a90bdfe2e10/task-005

## 목적

ExpireOrderUseCase 하나에서 기한에 도달한 주문을 만료하고 예약을 해제한다.

## 작업 범위

내부 만료 API를 구현한다. 공개 HTTP 만료 엔드포인트는 만들지 않으며 배치/Scheduler는 TASK-006으로 분리한다.

## 참고 문서

- D: `.agents/infos/domain/order/aggregate-root.md`, `.agents/infos/domain/order/usecase.md`, `.agents/infos/domain/inventory/usecase.md` (INV-UC-021~024), `.agents/infos/domain/payment/usecase.md`
- A: `.agents/infos/architecture/convention/application/application.md`, `.agents/infos/architecture/convention/presentation/EntryPoint.md`, `.agents/infos/architecture/convention/config/config.md`, `.agents/infos/architecture/convention/persist/persist.md`, `.agents/infos/architecture/exception.md`
- T: `.agents/infos/testing/test.md`
- BASE: `MAIN/order/internal/domain/Order.java`, `MAIN/order/internal/persist/OrderRepository.java`, `MAIN/inventory/api/ReleaseInventoryReservationApi.java`

## 구현 전 확인 사항

도메인 문서는 사용자가 직접 수정한다. 주문 기한 기준 만료, IN_PROGRESS/UNKNOWN/DONE 결제의 차단, READY 개별 기한 및 ABORTED/EXPIRED 이력의 비차단 규칙을 구현 전에 확인한다. 구현 Agent는 `.agents/infos/domain`을 읽기 전용 참고 자료로 사용하며 수정하지 않는다. 문서와 계획에 불일치가 남으면 사용자에게 보고한다.

## 의존 관계 및 충돌 관리

TASK-004의 주문 잠금 저장소와 오류 코드를 확장하므로 순차 수행한다. TASK-003은 전이 의존성으로 포함된다.

## SUB-TASK-001. Persist 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/persist/OrderRepository.java`
- `src/test/java/com/ecommerce/project/order/internal/persist/OrderRepositoryTest.java`

### 자세한 설명

orderId로 Root를 비관적 쓰기 잠금하여 조회하는 메서드를 추가한다.
TASK-004의 잠금 조회 구현 방식을 재사용하고 MySQL에서 주문별 잠금을 검증한다.
후보 배치 조회는 TASK-006에서 구현한다.

### Commit

- `feat: 만료 대상 주문 식별자 잠금 조회 추가`

## SUB-TASK-002. Domain 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/test/java/com/ecommerce/project/order/internal/domain/OrderTest.java`

### 자세한 설명

기존 Order.expire(currentTime)을 그대로 사용한다.
기한 전 거절, 정각과 기한 후 허용, READY 외 상태의 전이 금지 및 예외시 무변경 테스트 중 누락분만 보완한다.

### Commit

- `test: 주문 만료 도메인 경계 조건 보완`

## SUB-TASK-003. Application 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/application/usecase/ExpireOrderUseCase.java`
- `src/main/java/com/ecommerce/project/order/internal/application/command/ExpireOrderCommand.java`
- `src/main/java/com/ecommerce/project/order/internal/application/result/ExpireOrderResult.java`
- `src/main/java/com/ecommerce/project/order/internal/application/ExpireOrderUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/order/internal/exception/OrderErrorCode.java`
- `src/test/java/com/ecommerce/project/order/internal/application/ExpireOrderUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/order/ExpireOrderIntegrationTest.java`

### 자세한 설명

입력 orderId와 currentTime을 검증하고 주문을 잠근 뒤 READY 및 expiresAt <= currentTime을 재검증한다. 
종료·기한 전·결제 차단은 skipped Result로 반환한다. 
PrepareOrderTerminationApi(EXPIRE), Order.expire, ReleaseInventoryReservationApi를 하나의 트랜잭션에서 실행한다. 
IN_PROGRESS/UNKNOWN/DONE 결제가 하나라도 있으면 주문 기한이 지났어도 주문·결제·예약 상태를 유지한다. 
이 세 상태가 없으면 READY 결제의 개별 기한과 무관하게 주문 만료를 진행하며, 
ABORTED/EXPIRED 이력과 결제 없음도 허용한다. 
PrepareOrderTerminationApi에는 잠근 주문의 expiresAt을 orderExpiresAt으로 전달한다. 모든 READY 결제 만료·주문 만료·재고 해제는 함께 커밋하거나 롤백한다. Clock의 현재 시각은 상위 Application이 Command로 전달한다.

MySQL로 주문 기한 경계·결제 없음/복수 이력·CLOSING 재고 자동 CLOSED·재고 해제 실패의 세 모듈 롤백을 검증한다. 
READY 결제 기한이 주문 기한보다 늦어도 주문 만료가 진행되고, READY와 IN_PROGRESS/UNKNOWN/DONE이 섞이면 모두 유지되는지 검증한다. 
ABORTED/EXPIRED만 있거나 READY와 섞여 있어도 만료가 허용되는지 확인한다. 
별도 스레드의 취소 대 만료 및 만료 대 만료 경합에서 최종 상태 전이와 예약 해제가 한 번만 발생하는지 검증한다.

### Commit

- `feat: 주문별 만료 처리와 원자성 검증`

## 최종 검증 조건

- 기한에 도달한 READY 주문만 EXPIRED로 전이한다.
- 주문 기한에 따른 모든 READY 결제/주문/예약의 원자적 변경을 검증한다.
- READY의 개별 기한으로 주문 만료를 지연하지 않으며 IN_PROGRESS/UNKNOWN/DONE은 만료를 차단한다.
- 중복 만료·취소 경합에서도 중복 해제가 발생하지 않는다.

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

