# 재고-Application 리팩터링 구현 계획

## 작업 정보

- task_id: TASK-007
- depends_on: [TASK-003, TASK-006]
- branch_name: v1/refactor/refactor-code-convention-task-007
- worktree: .worktree/01a2c9d7-c477-77c1-9551-cf28988094ce/task-007

## 목적

생성·수량 변경·예약 처리에 외부 조건 검증과 조회·변환이 섞여 있으며 현재 Close 변경과 다른 흐름의 작성 방식이 다르다.

이 Task는 해당 도메인·계층에서 실제 필요한 정리만 수행한다. 기존 기능을 사용하는 사람은 같은 입력으로 같은 정상/오류 결과를 받아야 한다. 재고의 현재 경로 분리와 검증 오류 보완은 아래에 명시한 범위를 따른다.

## 작업 범위

- 하나의 도메인·계층이 Task(PR)이고, 아래 기능 묶음이 Sub-Task(커밋)이다.
- [전체 계획](overview/README.md)의 핵심 작성 기준·동작 보존·실행 조건을 함께 적용한다.
- 아래 소스 파일과 관련 테스트만 수정한다. 테스트는 동작 검증에 필요한 변경만 하며 포맷 통일을 목적으로 전체 테스트를 재작성하지 않는다.
- 이미 명확한 메서드는 유지한다. 단순 위임 메서드·새 공통 추상화·외부 계약 변경을 추가하지 않는다.

## 참고 문서

- 문서 키와 정확한 경로는 overview/README.md에서 확인한다: ARCH, APP, HTTP, PERSIST, CONFIG, ERROR, TEST 중 해당 계층 규칙을 적용한다.
- 도메인 진입점: `.agents/infos/domain/inventory.md`. 이 문서가 가리키는 aggregate-root·internal-object·usecase 규칙을 따른다.

## SUB-TASK-001. 생성·수량 정정

### 참고 문서

- 위 문서 키의 해당 계층 규칙 및 전체 계획의 동작 보존 조건.

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/application/CreateInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/UpdateInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/result/CreateInventoryResult.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/result/UpdateInventoryResult.java`
- 아래 회귀 테스트 중 해당 기능에 대응하는 테스트. 같은 파일이 필요하면 Sub-Task 순서대로 수정한다.

### 자세한 설명

권한·소유권·삭제/중복·배정 수량 조건과 도메인 행위를 구분한다. 의미 있는 ensure 이름, 조회 메서드, 결과 변환을 적용하되 CLOSED 초기 상태와 DB 제약/오류 매핑을 유지한다.

변경하는 코드의 매개변수 final, 의미 있는 변수·메서드 이름, 명시적 import, record 속성별 줄바꿈과 if/try 블록 배치를 일관되게 맞춘다. 기존 트랜잭션·프록시 호출·오류 우선순위와 상태 변경 순서를 보존한다.

### Commit

- `refactor: 재고-Application 생성·수량 정정`

## SUB-TASK-002. 예약·확정·해제

### 참고 문서

- 위 문서 키의 해당 계층 규칙 및 전체 계획의 동작 보존 조건.

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/application/ConfirmInventoryReservationApiImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/ReleaseInventoryReservationApiImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/ReserveInventoryApiImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/ReserveInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/result/ReserveInventoryResult.java`
- 아래 회귀 테스트 중 해당 기능에 대응하는 테스트. 같은 파일이 필요하면 Sub-Task 순서대로 수정한다.

### 자세한 설명

묶음 입력 검증, 루트 잠금, 가용량 확인, 전체 예약과 확정·해제 후 처리 순서를 드러낸다. 실패 목록·모두 성공/실패·기존 예약 종료와 트랜잭션을 보존한다.

변경하는 코드의 매개변수 final, 의미 있는 변수·메서드 이름, 명시적 import, record 속성별 줄바꿈과 if/try 블록 배치를 일관되게 맞춘다. 기존 트랜잭션·프록시 호출·오류 우선순위와 상태 변경 순서를 보존한다.

### Commit

- `refactor: 재고-Application 예약·확정·해제`

## SUB-TASK-003. 마감·재개·예약 상태 조회

### 참고 문서

- 위 문서 키의 해당 계층 규칙 및 전체 계획의 동작 보존 조건.

### 변경 대상

- `src/main/java/com/ecommerce/project/inventory/internal/application/CloseInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/GetOrderReservationStatusApiImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/ResumeInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/StartClosingInventoryApiImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/command/CloseInventoryCommand.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/result/CloseInventoryResult.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/result/ResumeInventoryResult.java`
- 아래 회귀 테스트 중 해당 기능에 대응하는 테스트. 같은 파일이 필요하면 Sub-Task 순서대로 수정한다.

### 자세한 설명

현재 Close 사용자 변경을 반영하고 판매자·Variant·재고를 명시하는 검증 이름과 결과 변환을 통일한다. 수동 마감/재개, 상품 삭제 협력 마감과 상태 조회의 다른 조건을 유지한다. 트랜잭션 설정·오류 우선순위를 바꾸지 않는다.

변경하는 코드의 매개변수 final, 의미 있는 변수·메서드 이름, 명시적 import, record 속성별 줄바꿈과 if/try 블록 배치를 일관되게 맞춘다. 기존 트랜잭션·프록시 호출·오류 우선순위와 상태 변경 순서를 보존한다.

### Commit

- `refactor: 재고-Application 마감·재개·예약 상태 조회`

## 관련 회귀 테스트

- `src/test/java/com/ecommerce/project/inventory/ConfirmInventoryReservationApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/inventory/CreateInventoryDeletionConcurrencyIntegrationTest.java`
- `src/test/java/com/ecommerce/project/inventory/GetOrderReservationStatusApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/inventory/InventorySalesConcurrencyIntegrationTest.java`
- `src/test/java/com/ecommerce/project/inventory/ReleaseInventoryReservationApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/inventory/ReserveInventoryApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/inventory/ResumeInventoryDeletionConcurrencyIntegrationTest.java`
- `src/test/java/com/ecommerce/project/inventory/StartClosingInventoryApiIntegrationTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/CloseInventoryUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/ConfirmInventoryReservationApiImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/CreateInventoryUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/GetOrderReservationStatusApiImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/ReleaseInventoryReservationApiImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/ReserveInventoryApiImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/ReserveInventoryUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/ResumeInventoryUseCaseImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/StartClosingInventoryApiImplTest.java`
- `src/test/java/com/ecommerce/project/inventory/internal/application/UpdateInventoryUseCaseImplTest.java`
- InventorySalesConcurrencyIntegrationTest와 생성/재개 삭제 경쟁 테스트를 회귀 대상으로 함께 사용한다. 다른 Task 소유 테스트는 읽기·실행만 한다.

## 최종 검증 조건

- 위 문제의 실행 흐름·검증/변환·이름과 선언 형식이 읽기 쉽게 정리된다. 의미 없는 파일 변경이나 테스트 추가가 없다.
- 기존 공개 API·HTTP 응답·도메인 규칙·잠금 순서·트랜잭션 경계·수량/금액·시간 계산·오류 우선순위를 보존한다.
- 각 Sub-Task에 명시한 정상·실패·동시성 동작을 기존 회귀 테스트로 확인한다. 검증 예외와 새 재고 경로는 위에 명시한 실제 MVC 검증으로 확인한다.
- Implementation/Review/Publish 역할을 따르며 Review Agent는 논리 검토만 수행한다. 최종 전체 테스트·빌드와 완료 판정은 실행기를 따른다.
- 실행하지 못한 검증과 환경 제약을 보고하고, 이를 통과로 보고하지 않는다. 모든 Task의 COMPLETED 판정이 전체 완료 조건이다.

## 기존 사용자 변경

user-change-snapshot.json의 다음 파일 원문을 참고해 기존 작업을 보존한다. Worktree는 원문을 자동으로 복사하지 않으므로 이를 누락하지 않으며, 충돌 시 사용자 변경을 임의 덮어쓰지 않는다.

- `src/main/java/com/ecommerce/project/inventory/internal/application/CloseInventoryUseCaseImpl.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/command/CloseInventoryCommand.java`
- `src/main/java/com/ecommerce/project/inventory/internal/application/result/CloseInventoryResult.java`
