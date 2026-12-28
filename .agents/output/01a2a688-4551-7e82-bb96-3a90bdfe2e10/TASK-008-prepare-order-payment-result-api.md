# 주문 결제 결과 반영 준비 API 구현 계획

## 작업 정보

- task_id: TASK-008
- depends_on: [TASK-007]
- branch_name: v1/feat/order-api-task-008
- worktree: .worktree/01a2a688-4551-7e82-bb96-3a90bdfe2e10/task-008

## 목적

PrepareOrderPaymentResultApi 하나로 결제 결과 반영 전에 주문을 잠그고 현재 상태를 확인한다.

## 작업 범위

이미 종료된 주문도 조회하여 중복 결과를 처리할 수 있는 준비 계약이다. 
결제 대상 유효성 검증이나 실제 상태 변경을 포함하지 않는다.

## 참고 문서

- D: `.agents/infos/domain/order/aggregate-root.md`, `.agents/infos/domain/order/internal-object.md`, `.agents/infos/domain/payment/usecase.md` (PAY-UC-003~007,019~027,041,060~064)
- A: `.agents/infos/architecture/module/spring-modulith.md`, `.agents/infos/architecture/convention/api/api.md`, `.agents/infos/architecture/convention/application/ApiImpl.md`, `.agents/infos/architecture/exception.md`
- T: `.agents/infos/testing/test.md`
- BASE: `MAIN/order/internal/domain/Order.java`, `MAIN/order/internal/persist/OrderRepository.java`, `MAIN/inventory/api/ConfirmInventoryReservationApi.java`, `MAIN/inventory/api/ReleaseInventoryReservationApi.java`

## 의존 관계 및 충돌 관리

TASK-007 이후 순차 병합하여 공통 주문 공개 API 패키지와 오류 코드 사용을 정리한다. 
Repository 추가 변경은 없다.

## SUB-TASK-001. API 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/order/api/PrepareOrderPaymentResultApi.java`
- `src/main/java/com/ecommerce/project/order/api/request/PrepareOrderPaymentResultReq.java`
- `src/main/java/com/ecommerce/project/order/api/response/PrepareOrderPaymentResultRes.java`

### 자세한 설명

입력 orderId, 반환 orderId/totalAmount/공개 상태 값을 정의한다. 
MANDATORY, 주문 우선 잠금, 호출자 트랜잭션 종료까지 유지라는 계약을 명시한다. 
READY/기한 제한을 두지 않아 최종 상태의 중복 결과를 확인할 수 있다. 
외부 HTTP로 노출하지 않는다.

### Commit

- `feat: 주문 결제 결과 반영 준비 계약 추가`

## SUB-TASK-002. Application 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/application/PrepareOrderPaymentResultApiImpl.java`
- `src/test/java/com/ecommerce/project/order/internal/application/PrepareOrderPaymentResultApiImplTest.java`
- `src/test/java/com/ecommerce/project/order/PrepareOrderPaymentResultApiIntegrationTest.java`

### 자세한 설명

TASK-005의 orderId 잠금 조회와 TASK-007까지의 오류 코드를 재사용한다. 
미존재 주문만 비즈니스 오류로 처리하며 READY/PAID/CANCELLED/EXPIRED 모두 공개 상태로 반환한다. 
내부 OrderStatus는 API 전용 값으로 변환한다. 
실제 MySQL 트랜잭션으로 Root 잠금 유지·트랜잭션 없는 호출 거절·기한 지난 주문 및 최종 상태 조회를 검증한다. 
조회만으로 주문·결제·예약 상태가 변경되지 않아야 한다.

### Commit

- `feat: 주문 결제 결과 반영 준비 구현 및 검증`

## 최종 검증 조건

- 최종 상태와 기한 경과 여부에 관계없이 존재하는 주문을 잠근 뒤 반환한다.
- 주문/결제/예약을 변경하지 않고 내부 모델을 노출하지 않는다.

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

