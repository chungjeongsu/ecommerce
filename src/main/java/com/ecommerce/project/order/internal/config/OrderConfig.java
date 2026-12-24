package com.ecommerce.project.order.internal.config;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
@Configuration
@EnableConfigurationProperties(OrderProperties.class)
public class OrderConfig { @Bean public Clock orderClock() { return Clock.systemDefaultZone(); } }
