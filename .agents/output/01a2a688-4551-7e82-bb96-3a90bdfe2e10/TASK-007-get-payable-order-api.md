# 결제 대상 주문 확인 API 구현 계획

## 작업 정보

- task_id: TASK-007
- depends_on: [TASK-005]
- branch_name: v1/feat/order-api-task-007
- worktree: .worktree/01a2a688-4551-7e82-bb96-3a90bdfe2e10/task-007

## 목적

GetPayableOrderApi 하나로 결제 가능한 주문 정보와 공통 주문 잠금을 제공한다.

## 작업 범위

주문 측 결제 대상 검증 공개 계약만 구현하며 Payment의 생성·승인 흐름은 구현하지 않는다.

## 참고 문서

- D: `.agents/infos/domain/order/aggregate-root.md`, `.agents/infos/domain/order/internal-object.md`, `.agents/infos/domain/payment/usecase.md` (PAY-UC-003~007,019~027,041,060~064)
- A: `.agents/infos/architecture/module/spring-modulith.md`, `.agents/infos/architecture/convention/api/api.md`, `.agents/infos/architecture/convention/application/ApiImpl.md`, `.agents/infos/architecture/exception.md`
- T: `.agents/infos/testing/test.md`
- BASE: `MAIN/order/internal/domain/Order.java`, `MAIN/order/internal/persist/OrderRepository.java`, `MAIN/inventory/api/ConfirmInventoryReservationApi.java`, `MAIN/inventory/api/ReleaseInventoryReservationApi.java`

## 의존 관계 및 충돌 관리

TASK-005까지 공통 잠금 조회가 준비된다. 
TASK-006과 변경 파일이 겹치지 않아 병렬 수행 가능하다.

## SUB-TASK-001. API 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/order/api/GetPayableOrderApi.java`
- `src/main/java/com/ecommerce/project/order/api/request/GetPayableOrderReq.java`
- `src/main/java/com/ecommerce/project/order/api/response/GetPayableOrderRes.java`

### 자세한 설명

입력 buyerId/orderCode와 반환 orderId/orderCode/totalAmount/expiresAt/reservationCompleted를 정의한다. 
MANDATORY 트랜잭션 및 주문 → Payment → Inventory 잠금 순서를 호출 계약에 명시한다. 
Entity나 내부 상태 enum을 노출하지 않는다.

### Commit

- `feat: 결제 대상 주문 확인 공개 계약 추가`

## SUB-TASK-002. Application 계층

### 참고 문서

D, A, T, BASE

### 변경 대상

- `src/main/java/com/ecommerce/project/order/internal/application/GetPayableOrderApiImpl.java`
- `src/main/java/com/ecommerce/project/order/internal/exception/OrderErrorCode.java`
- `src/test/java/com/ecommerce/project/order/internal/application/GetPayableOrderApiImplTest.java`
- `src/test/java/com/ecommerce/project/order/GetPayableOrderApiIntegrationTest.java`

### 자세한 설명

buyerId와 orderCode를 입력받아 구매자 권한·소유권, READY와 기한을 확인하고
orderId/orderCode/totalAmount/expiresAt 및 예약이 완료된 주문임을 나타내는 공개 값을 반환한다. 
주문·예약 생성이 하나의 트랜잭션으로 커밋된 READY 주문이라는 사실을 사용하며 재고 내부 저장소를 조회하지 않는다. 
소유권·상태·기한 불일치는 명확한 BusinessException으로 처리한다.

MANDATORY 트랜잭션과 주문 Root 잠금을 사용하여 호출자의 결제 생성/승인 시작 트랜잭션까지 잠금을 유지한다. 
이후 Payment 변경·Inventory 변경은 주문 → Payment → Inventory 순서로 수행해야 한다고 계약에 명시한다.
모든 결제 생성·승인 시작 경로에서 이 계약을 같은 트랜잭션으로 먼저 호출해야 하며, 
이 절차를 사용하지 않는 미래 Payment 구현의 경합까지 해결했다고 주장하지 않는다.

TASK-004의 orderCode 잠금 조회와 TASK-001의 구매자 권한 API, TASK-002의 Clock을 재사용한다. 
별도의 Repository·Config 변경은 없다. 
미존재·타인 소유·판매자/탈퇴·기한·종료 상태, 트랜잭션 없는 호출 거절과 트랜잭션 종료까지의 잠금 유지를 검증한다. 
승인 시작과 취소의 양방향 경합은 실제 트랜잭션에서 이 공개 계약을 준수하는 테스트 호출자로 확인한다. 
향후 PG 연동 완료를 뜻하지 않는다.

### Commit

- `feat: 결제 대상 주문 검증 구현 및 통합 검증`

## 최종 검증 조건

- 소유 구매자의 기한 내 READY 주문만 반환하고 총액/예약 완료 정보가 일치한다.
- 호출자 트랜잭션 동안 주문 잠금이 유지되고 없는 트랜잭션에서 거절된다.
- 취소 선행시 승인 시작 검증이 거절되고 IN_PROGRESS 선행시 취소가 차단된다.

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

