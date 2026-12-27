package com.ecommerce.project.payment.internal.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "payment.expiration")
public record PaymentExpirationProperties(@DefaultValue("false") boolean enabled,
        @DefaultValue("100") int batchSize, @DefaultValue("1m") Duration interval) {
    public PaymentExpirationProperties {
        if (batchSize < 1 || interval == null || interval.isNegative() || interval.isZero()) {
            throw new IllegalArgumentException("결제 만료 설정은 양수여야 합니다.");
        }
    }
}
