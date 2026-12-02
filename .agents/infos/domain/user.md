---
name: user
description: User 도메인 문서의 구조와 진입점을 정의한다.
---

# User 도메인

User의 상세 규칙은 다음 분할 문서를 기준으로 한다.

- [`aggregate-root.md`](user/aggregate-root.md): User Root Aggregate
- [`internal-object.md`](user/internal-object.md): UserRole과 UserStatus
- [`usecase.md`](user/usecase.md): 가입·인증·세션·권한 관련 유스케이스

## 책임

- 사용자 계정과 인증 정보 관리
- 구매자·판매자 역할 관리
- 사용자 권한과 회원 탈퇴 상태 관리
