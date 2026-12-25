package com.ecommerce.project.order.internal.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

@ConfigurationProperties(prefix = "order")
public record OrderProperties(@DefaultValue("30m") Duration expirationDuration,
                              @DefaultValue ExpirationScheduler expirationScheduler) {
    @ConstructorBinding
    public OrderProperties {
        if (expirationDuration == null || expirationDuration.isNegative() || expirationDuration.isZero()) {
            throw new IllegalArgumentException("주문 유효 시간은 양수여야 합니다.");
        }
    }

    public OrderProperties(Duration expirationDuration) {
        this(expirationDuration, new ExpirationScheduler(true, Duration.ofSeconds(60)));
    }

    public record ExpirationScheduler(@DefaultValue("true") boolean enabled,
                                      @DefaultValue("60s") Duration fixedDelay) {
        public ExpirationScheduler {
            if (fixedDelay == null || fixedDelay.isNegative() || fixedDelay.isZero()) {
                throw new IllegalArgumentException("주문 만료 실행 주기는 양수여야 합니다.");
            }
        }
    }
}
