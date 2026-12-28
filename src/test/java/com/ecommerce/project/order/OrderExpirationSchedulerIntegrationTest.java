package com.ecommerce.project.order;

import com.ecommerce.project.order.internal.application.usecase.ExpireOrdersUseCase;
import com.ecommerce.project.order.internal.presentation.scheduler.OrderExpirationScheduler;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.MapPropertySource;
import org.springframework.scheduling.annotation.EnableScheduling;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;

class OrderExpirationSchedulerIntegrationTest {
    @Test @DisplayName("활성 스케줄러는 실제로 유스케이스를 반복 실행한다")
    void enabled() throws Exception {
        // given
        try (var context = context(true)) {
            // when
            boolean repeated = context.getBean(CountDownLatch.class).await(5, TimeUnit.SECONDS);
            // then
            assertThat(context.getBeansOfType(OrderExpirationScheduler.class)).hasSize(1);
            assertThat(repeated).isTrue();
        }
    }

    @Test @DisplayName("비활성 스케줄러는 등록되거나 실행되지 않는다")
    void disabled() throws Exception {
        // given
        try (var context = context(false)) {
            // when
            boolean invoked = context.getBean(CountDownLatch.class).await(300, TimeUnit.MILLISECONDS);
            // then
            assertThat(context.getBeansOfType(OrderExpirationScheduler.class)).isEmpty();
            assertThat(invoked).isFalse();
            assertThat(context.getBean(CountDownLatch.class).getCount()).isEqualTo(2);
        }
    }

    private AnnotationConfigApplicationContext context(boolean enabled) {
        var context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                "order.expiration-scheduler.enabled", Boolean.toString(enabled),
                "order.expiration-scheduler.fixed-delay", "50ms")));
        context.register(SchedulerTestConfig.class);
        context.refresh();
        return context;
    }

    @Configuration(proxyBeanMethods = false)
    @EnableScheduling
    @Import(OrderExpirationScheduler.class)
    static class SchedulerTestConfig {
        @Bean CountDownLatch calls() { return new CountDownLatch(2); }
        @Bean ExpireOrdersUseCase expireOrdersUseCase(CountDownLatch calls) { return calls::countDown; }
    }
}
