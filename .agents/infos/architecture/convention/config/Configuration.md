---
name: config-bean-convention
description: Spring Configuration과 Bean 구성 규칙을 정의한다.
---

# Configuration

## 1. 명명

- 설정 클래스 이름은 `{Purpose}Config` 형식을 사용한다.
- 모듈 전용 설정은 해당 모듈의 `internal/config`에 둔다.
- 공통 설정은 특정 도메인에 종속되지 않을 때만 `global/config`에 둔다.

## 2. 기본 구조

- `@Configuration`으로 설정 클래스를 선언한다.
- Bean 생성에 필요한 설정은 Properties 객체로 주입받는다.
- `@Bean` 메서드 안에서 환경변수를 직접 조회하지 않는다.
- 실행 환경별 대체 구현이 필요할 때만 `@Profile`을 사용한다.
- Bean 생성 메서드에 유스케이스나 도메인 로직을 작성하지 않는다.

```java
@Configuration
class PaymentConfig {

    @Bean
    PaymentClient paymentClient(PaymentProperties properties) {
        return new PaymentClient(properties.timeout());
    }
}
```

```java
@Bean
@Profile("test")
PaymentClient testPaymentClient() {
    return new TestPaymentClient();
}
```

## 관련 문서

- [`config.md`](config.md)
- [`Properties.md`](Properties.md)
