package com.ecommerce.project.payment;

import com.ecommerce.project.payment.internal.infra.client.PgClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.mockito.Mockito.mock;

@Configuration(proxyBeanMethods = false)
public class PgClientTestConfiguration {
    @Bean
    @ConditionalOnMissingBean(PgClient.class)
    PgClient pgClient() {
        return mock(PgClient.class);
    }
}
