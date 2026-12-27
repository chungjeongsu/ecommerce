package com.ecommerce.project.payment.internal.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "payment.recovery")
public record PaymentProperties(@DefaultValue("false") boolean enabled,
        @DefaultValue("100") int batchSize, @DefaultValue("1m") Duration interval,
        @DefaultValue("5m") Duration stalledAfter) {
    public PaymentProperties {
        if (batchSize < 1 || interval == null || interval.isNegative() || interval.isZero()
                || stalledAfter == null || stalledAfter.isNegative() || stalledAfter.isZero()) {
            throw new IllegalArgumentException("결제 복구 설정은 양수여야 합니다.");
        }
    }
}
