---
name: payment-internal-object
description: Payment Aggregate 내부 객체의 속성, 규칙 및 행위별 적용 규칙을 정의한다.
---

# Payment Internal Object

## PaymentStatus

### 값

- READY
- IN_PROGRESS
- UNKNOWN
- DONE
- ABORTED
- EXPIRED

### 규칙

- [PAY-OBJ-001] PaymentStatus는 `READY`, `IN_PROGRESS`, `UNKNOWN`, `DONE`, `ABORTED`, `EXPIRED` 중 하나다.
- [PAY-OBJ-002] `READY` 상태에서는 `IN_PROGRESS` 또는 `EXPIRED` 상태로만 전이할 수 있다.
- [PAY-OBJ-003] 승인 전인 `READY` 결제는 Payment가 자신의 만료 시각에 도달했을 때 `EXPIRED`로 전환한다.
- [PAY-OBJ-004] `IN_PROGRESS → DONE`, `ABORTED`, `UNKNOWN` 전이만 허용한다.
- [PAY-OBJ-005] PG 승인 유효 시간이 지나면 `IN_PROGRESS → EXPIRED`로 전이한다.
- [PAY-OBJ-006] `UNKNOWN → DONE`, `ABORTED`, `EXPIRED` 전이만 허용한다.
- [PAY-OBJ-007] `DONE`, `ABORTED`, `EXPIRED`는 최종 상태이며 다른 상태로 전이할 수 없다.

### 행위

#### 결제 승인 시작

- PAY-OBJ-001
- PAY-OBJ-002

#### 결제 만료

- PAY-OBJ-003
- PAY-OBJ-005

#### 결제 결과 반영

- PAY-OBJ-004
- PAY-OBJ-006
- PAY-OBJ-007
