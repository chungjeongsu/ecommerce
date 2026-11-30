---
name: payment
description: Payment 도메인 문서의 구조와 진입점을 정의한다.
---

# Payment 도메인

Payment의 상세 규칙은 다음 분할 문서를 기준으로 한다.

- [`aggregate-root.md`](payment/aggregate-root.md): Payment Root Aggregate
- [`internal-object.md`](payment/internal-object.md): PaymentStatus
- [`usecase.md`](payment/usecase.md): 결제 생성·승인·복구·재시도·만료 유스케이스

## 책임

- 결제 대상 주문과 요청 금액 관리
- 결제 멱등키와 PG 거래 식별 정보 관리
- 결제 승인 상태와 결과 불확실 상태 관리
