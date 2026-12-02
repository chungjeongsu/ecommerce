---
name: config-properties-convention
description: ConfigurationProperties 설정 객체의 명명과 기본 구조를 정의한다.
---

# ConfigurationProperties

## 1. 명명

- 이름은 `{Purpose}Properties` 형식을 사용한다.
- 설정 접두사는 설정 목적을 표현한다.
- 관련 설정값은 하나의 Properties 객체로 묶는다.

## 2. 기본 구조

- `internal/config`에 둔다.
- `record`처럼 불변 객체로 작성한다.
- 설정값 검증이 필요하면 Bean 생성 시점에 검증한다.
- 설정 객체에 도메인 규칙과 환경별 분기 로직을 넣지 않는다.

```java
@Validated
@ConfigurationProperties(prefix = "payment")
public record PaymentProperties(
        @Min(100) int timeout
) {
}
```

설정값을 사용하는 코드에서 `@Value`를 사용하지 않고 객체로 다룬다.

## 관련 문서

- [`config.md`](config.md)
- [`Configuration.md`](Configuration.md)
