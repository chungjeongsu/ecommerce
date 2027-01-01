package com.ecommerce.project.payment.internal.config;

import java.time.Duration;
import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("payment.toss")
public record TossPgProperties(
        @DefaultValue("https://api.tosspayments.com") URI baseUrl,
        String secretKey,
        @DefaultValue("3s") Duration connectTimeout,
        @DefaultValue("10s") Duration responseTimeout) {
    public TossPgProperties {
        if (baseUrl == null || baseUrl.getHost() == null
                || !("https".equals(baseUrl.getScheme()) || "http".equals(baseUrl.getScheme()))
                || baseUrl.getUserInfo() != null || baseUrl.getQuery() != null || baseUrl.getFragment() != null) {
            throw new IllegalArgumentException("Invalid payment.toss base URL");
        }
        if (secretKey == null || secretKey.isBlank()) {
            throw new IllegalArgumentException("payment.toss secret key is required");
        }
        if (connectTimeout == null || responseTimeout == null
                || connectTimeout.toMillis() <= 0 || responseTimeout.toMillis() <= 0) {
            throw new IllegalArgumentException("payment.toss timeouts must be positive milliseconds");
        }
    }

    @Override
    public String toString() {
        return "TossPgProperties[secretKey=REDACTED]";
    }
}
