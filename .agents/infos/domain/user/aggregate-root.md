---
name: user-aggregate-root
description: User Root Aggregate의 속성, 규칙 및 행위별 적용 규칙을 정의한다.
---

# User

## 책임

- 사용자 식별과 계정 정보 관리
- 이메일 중복 가입 방지
- 인증 정보 관리
- 구매자·판매자 역할 관리
- 사용자 권한의 기준 제공
- 회원 탈퇴 시 사용자 정보를 논리 삭제
- 논리 삭제된 사용자의 주문·결제 이력 보존

## 관계

- 다른 Aggregate와 직접적인 내부 관계를 갖지 않으며, 인증·주문·결제 협력은 User 유스케이스를 통해 처리한다.

## 속성

- id(Long)
- name(String)
- email(String)
- passwordHash(String)
- role(UserRole)
- status(UserStatus)

## 규칙

- [USR-AGG-001] 이메일은 기본적인 이메일 형식(`local-part@domain`)을 만족해야 한다.
- [USR-AGG-002] 사용자 이름은 필수이며 비어 있거나 공백일 수 없다.
- [USR-AGG-003] 사용자 이름은 최소 2자, 최대 6자여야 한다.
- [USR-AGG-004] 사용자는 `BUYER` 또는 `SELLER` 역할을 가진다.
- [USR-AGG-005] 사용자 역할은 생성 시 결정하며 가입 후 변경할 수 없다.
- [USR-AGG-006] 회원 탈퇴한 사용자의 주문·결제 이력은 보존한다.

## 행위

### 사용자 생성

- USR-AGG-001
- USR-AGG-002
- USR-AGG-003
- USR-AGG-004
- USR-AGG-005

### 사용자 이름 변경

- USR-AGG-002
- USR-AGG-003

### 회원 탈퇴

- USR-AGG-006
