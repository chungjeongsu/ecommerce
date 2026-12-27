package com.ecommerce.project.payment.internal.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@EnableConfigurationProperties(PaymentProperties.class)
public class PaymentSchedulingConfig {
    @org.springframework.context.annotation.Bean
    public java.time.Duration paymentRecoveryInterval(PaymentProperties properties) {
        return properties.interval();
    }
}
