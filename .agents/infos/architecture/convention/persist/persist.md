---
name: persist-convention
description: Persist 계층의 역할과 세부 컨벤션 문서의 진입점을 정의한다.
---

# Persist

## 목적

`internal/persist`는 데이터의 저장·조회와 영속성 모델 변환을 담당한다.

Persist의 기술 세부사항은 Application과 Domain에 노출하지 않는다.

## 구조

```text
{module}/internal/persist/
├─ {Name}Entity.java
├─ {Name}Repository.java           # Repository 인터페이스
├─ {Name}RepositoryCustom.java     # 직접 구현이 필요한 경우
├─ {Name}RepositoryImpl.java       # Custom 구현체
└─ ...
```

## 공통 원칙

- 실제 책임이 있을 때만 Entity, Repository, Query 구현을 생성한다.
- JPA Entity와 Repository는 Persist 내부에 둔다.
- Application은 Persist가 제공하는 Repository를 사용하고, Domain은 JPA·JDBC를 알지 않는다.
- 영속성 모델과 Domain 객체가 다르면 변환 책임은 Persist에 둔다.
- Aggregate 변경 조회는 Root와 필요한 내부 객체를 함께 로딩한다.
- 다른 모듈은 해당 모듈의 Persist에 직접 의존하지 않는다.
- 스키마 변경과 Entity 매핑은 [`flyway.md`](../../tool/flyway.md)와 함께 확인한다.

## 애그리거트 잠금과 데드락 방지

동시 변경을 직렬화해야 하는 업무는 루트 행을 공통 잠금 지점으로 사용한다. Application이 트랜잭션과 호출 순서를 정하고, Repository가 루트 ID로 잠금을 획득한다. 이 규칙은 리팩토링의 구현 기준이다.

| 유형 순서 | 공통 잠금 행 | 적용 예 |
|---|---|---|
| 1. User | 사용자 ID | 계정 변경. 구매자·판매자 권한의 일반 조회는 이 잠금을 요구하지 않는다. |
| 2. Product | 상품 ID | Variant의 변경·삭제, 재고 재개 중 삭제 방지 |
| 3. Order | 주문 ID | 동일 주문의 승인 시작과 취소·만료 간 조율 |
| 4. Payment | 결제 시도 ID | 동일 주문에 속한 결제 시도들의 상태 변경 |
| 5. Inventory | 재고 ID | 수량 조정, InventoryReservation 예약·확정·해제 |

1. 트랜잭션이 필요로 하는 루트만 위 순서로 잠근다. 같은 유형이 여러 개면 중복 ID를 제거하고 루트 ID 오름차순으로 확보한다. 호출자가 보유한 잠금까지 포함해 전체 순서를 판단한다.
2. Variant나 예약 ID로 시작해도 소유한 루트를 먼저 잠근 뒤, 그 트랜잭션에서 소유 관계와 상태를 다시 확인하고 변경한다. API·스케줄러·복구 작업 등 같은 데이터를 쓰는 모든 경로가 이 규약에 참여해야 한다.
3. 루트 잠금은 자식 행에 자동으로 전파되지 않는다. 내부 엔티티 UPDATE, INSERT, 외래키·고유키 검사, 조인 잠금 조회와 JPA flush도 실제 잠금을 획득할 수 있다. 먼저 루트 ID 순서로 확보한 뒤 내부 행을 수정한다. 새 루트 생성 경합은 기존 상위 루트가 있으면 그 루트에서 조율하고, 중복 생성은 DB 유일 제약으로도 보호한다.
4. PG 등 외부 호출 전에 DB 트랜잭션을 종료한다. 결과 반영은 새 트랜잭션에서 같은 순서로 잠금을 다시 획득하고 상태를 재검증한다.

예를 들어 T1이 Product를 보유한 채 Inventory를 기다리고 T2가 Inventory를 보유한 채 같은 Product를 기다리면 순환 대기가 된다. 삭제와 판매 재개 양쪽에서 Product → Inventory 순서를 사용하면 이 두 루트 사이의 역순 경로를 없앨 수 있다. 동일한 재고 묶음을 반대 순서로 요청하는 경우에도 같은 ID 순서를 적용한다.

**검증 기준.** 조회 결과의 `ORDER BY`와 메서드 이름만으로 실제 잠금 순서를 단정하지 않는다. 운영 DB와 같은 엔진에서 두 트랜잭션을 겹쳐 실행하고 SQL·실행계획·잠금 대기 그래프와 최종 상태를 확인한다. 검사 사례는 삭제 ↔ 재개, 승인 ↔ 주문 만료, 반대 순서의 복수 재고 예약이다. 인덱스·내부 행 잠금 등으로 인한 데드락 가능성은 별도로 검증한다.

## 세부 문서

- [`Entity.md`](Entity.md): JPA Entity와 Domain 변환 예시
- [`Repository.md`](Repository.md): Repository와 직접 구현 예시
- [`Query.md`](Query.md): JPQL·JDBC·Aggregate 조회 예시
