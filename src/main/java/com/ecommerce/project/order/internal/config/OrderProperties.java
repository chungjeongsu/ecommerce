package com.ecommerce.project.order.internal.config;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
@ConfigurationProperties(prefix = "order")
public record OrderProperties(Duration expirationDuration) {
    public OrderProperties { if (expirationDuration == null) expirationDuration = Duration.ofMinutes(30); if (expirationDuration.isNegative() || expirationDuration.isZero()) throw new IllegalArgumentException("주문 유효 시간은 양수여야 합니다."); }
}
