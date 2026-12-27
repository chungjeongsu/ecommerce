package com.ecommerce.project.payment.internal.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PaymentConfig {
    @Bean
    public Clock paymentClock() { return Clock.systemDefaultZone(); }
}
