---
name: user-usecase
description: User 유스케이스와 인증·세션 정책의 규칙 및 행위별 적용 규칙을 정의한다.
---

# User UseCase

## 규칙

- [USR-UC-001] 로그인 성공 시 예측할 수 없는 Session ID를 생성하고 Redis에 세션을 저장한다.
- [USR-UC-002] 세션에는 사용자 식별과 권한 확인에 필요한 최소 정보만 저장한다.
- [USR-UC-003] Session ID는 Cookie로 전달한다.
- [USR-UC-004] Cookie는 `HttpOnly`, `Secure` 설정을 적용한다.
- [USR-UC-005] 사용자와 Session ID는 1:N 관계로 관리한다.
- [USR-UC-006] 브라우저·장치별 세션은 서로 독립적으로 관리한다.
- [USR-UC-007] 로그아웃 시 현재 세션을 서버에서 무효화하고 Cookie 삭제를 요청한다.
- [USR-UC-008] 사용하지 않는 세션은 마지막 요청 이후 30분이 지나면 만료한다.
- [USR-UC-009] 세션은 로그인 후 8시간이 지나면 요청 여부와 관계없이 절대 만료한다.
- [USR-UC-010] 동시 세션 수는 제한하지 않는다.
- [USR-UC-011] 비밀번호는 BCrypt 단방향 해시로 저장한다.
- [USR-UC-012] 비밀번호 원문과 복호화 가능한 형태의 비밀번호를 저장하지 않는다.
- [USR-UC-013] 비밀번호는 최소 7자 이상이어야 한다.
- [USR-UC-014] 비밀번호는 최대 8자 이하여야 한다.
- [USR-UC-015] 로그인 실패 횟수 제한과 계정 잠금은 적용하지 않는다.

- [USR-UC-016] 동일한 이메일이라도 역할이 다르면 가입할 수 있다.
- [USR-UC-017] 동일한 이메일과 동일한 역할 조합으로는 중복 가입할 수 없다.
- [USR-UC-018] `WITHDRAWN` 사용자가 사용했던 이메일로는 다시 가입할 수 없다.
- [USR-UC-019] 이메일은 입력된 문자열을 그대로 비교하며 대소문자나 공백을 임의로 정규화하지 않는다.
- [USR-UC-020] 비밀번호는 BCrypt 해시 형태로 저장한다.
- [USR-UC-021] 비밀번호는 7자 이상 8자 이하여야 한다.

- [USR-UC-022] 인증 정보와 비밀번호 원문을 외부에 노출하지 않는다.
- [USR-UC-023] 인증된 사용자는 자신의 정보만 조회할 수 있다.
- [USR-UC-024] 인증된 사용자는 자신의 사용자 이름만 변경할 수 있다.
- [USR-UC-025] 사용자 이름 변경 시에도 2~6자와 공백 불가 규칙을 적용한다.

- [USR-UC-026] 인증된 사용자는 본인 인증 후 자신의 비밀번호를 변경할 수 있다.
- [USR-UC-027] 비밀번호 변경 시에도 7~8자와 BCrypt 해시 규칙을 적용한다.

- [USR-UC-028] 판매자는 자신의 상품과 재고를 관리할 수 있다.
- [USR-UC-029] 구매자는 주문과 결제를 요청할 수 있다.
- [USR-UC-030] 다른 사용자의 주문·정산 정보에 무단 접근할 수 없다.
- [USR-UC-031] 논리 삭제된 사용자는 로그인하거나 새로운 기능을 사용할 수 없다.

## 행위

### 로그인

- USR-UC-001
- USR-UC-002
- USR-UC-003
- USR-UC-004
- USR-UC-005
- USR-UC-006
- USR-UC-008
- USR-UC-009
- USR-UC-010
- USR-UC-011
- USR-UC-012
- USR-UC-013
- USR-UC-014
- USR-UC-015
- USR-UC-031

### 로그아웃

- USR-UC-007

### RegisterUserUseCase

- USR-UC-016
- USR-UC-017
- USR-UC-018
- USR-UC-019
- USR-UC-020
- USR-UC-021

### UpdateUserUseCase

- USR-UC-022
- USR-UC-023
- USR-UC-024
- USR-UC-025

### 사용자 정보 조회

- USR-UC-022
- USR-UC-023

### ChangePasswordUseCase

- USR-UC-022
- USR-UC-026
- USR-UC-027

### AuthorizeUserUseCase

- USR-UC-028
- USR-UC-029
- USR-UC-030
- USR-UC-031
