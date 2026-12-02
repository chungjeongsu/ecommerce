---
name: user-internal-object
description: User Aggregate 내부 객체의 속성, 규칙 및 행위별 적용 규칙을 정의한다.
---

# User Internal Object

## UserRole

### 값

- BUYER
- SELLER

### 규칙

- [USR-OBJ-001] UserRole은 `BUYER` 또는 `SELLER` 중 하나다.
- [USR-OBJ-002] UserRole은 가입 후 변경할 수 없다.

### 행위

#### 역할 결정

- USR-OBJ-001
- USR-OBJ-002

## UserStatus

### 값

- ACTIVE
- WITHDRAWN

### 규칙

- [USR-OBJ-003] 회원가입한 사용자는 `ACTIVE` 상태로 시작한다.
- [USR-OBJ-004] 회원 탈퇴 시 `WITHDRAWN` 상태로 변경한다.
- [USR-OBJ-005] `WITHDRAWN` 상태에서 `ACTIVE`로 되돌릴 수 없다.

### 행위

#### 회원 탈퇴

- USR-OBJ-003
- USR-OBJ-004
- USR-OBJ-005
