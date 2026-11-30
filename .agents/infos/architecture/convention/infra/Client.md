---
name: infra-client-convention
description: 외부 시스템 Client의 계약, 구현과 호출 세부사항 규칙을 정의한다.
---

# Infra Client

## 1. 명명

- 외부 기능 계약은 `{Purpose}Client` 인터페이스로 정의한다.
- 구현체는 `{Provider}{Purpose}ClientImpl` 형식을 사용한다.
- 외부 시스템의 종류나 역할이 다르면 Client를 분리한다.

## 2. 기본 구조

- Client는 `internal/infra/client`에 둘 수 있다.
- Application은 Client 인터페이스에 의존한다.
- 구현체는 URL, HTTP Method, Header, 인증, 직렬화와 기술 오류를 관리한다.
- 외부 시스템의 Request·Response를 Application 모델로 변환한다.
- Client 안에서 주문·결제·재고 같은 도메인 규칙을 판단하지 않는다.

```text
PgClient
└─ TossPgClientImpl
```

```java
public interface PgClient {

    PgApprovalRes approve(PgApprovalReq request);
}
```

```java
@Component
public class TossPgClientImpl implements PgClient {

    @Override
    public PgApprovalRes approve(final PgApprovalReq request) {
        // Toss Payments 호출
        return ...;
    }
}
```

## 관련 문서

- [`infra.md`](infra.md)
- [`Request.md`](Request.md)
- [`Response.md`](Response.md)
