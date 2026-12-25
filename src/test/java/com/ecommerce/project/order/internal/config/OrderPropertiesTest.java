package com.ecommerce.project.order.internal.config;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.assertThat;

class OrderPropertiesTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(OrderConfig.class);

    @Test @DisplayName("스케줄 설정 기본값을 바인딩한다")
    void defaults() {
        // when & then
        runner.run(context -> {
            var properties = context.getBean(OrderProperties.class);
            assertThat(properties.expirationDuration()).isEqualTo(Duration.ofMinutes(30));
            assertThat(properties.expirationScheduler().enabled()).isTrue();
            assertThat(properties.expirationScheduler().fixedDelay()).isEqualTo(Duration.ofSeconds(60));
        });
    }

    @Test @DisplayName("사용자 주문 설정을 바인딩한다")
    void custom() {
        // when & then
        runner.withPropertyValues("order.expiration-duration=45m", "order.expiration-scheduler.enabled=false", "order.expiration-scheduler.fixed-delay=2s").run(context -> {
            var properties = context.getBean(OrderProperties.class);
            assertThat(properties.expirationDuration()).isEqualTo(Duration.ofMinutes(45));
            assertThat(properties.expirationScheduler().enabled()).isFalse();
            assertThat(properties.expirationScheduler().fixedDelay()).isEqualTo(Duration.ofSeconds(2));
        });
    }

    @Test @DisplayName("0과 음수 실행 주기는 거부한다")
    void invalidDelay() {
        // when & then
        for (String delay : new String[]{"0s", "-1s"}) {
            runner.withPropertyValues("order.expiration-scheduler.fixed-delay=" + delay).run(context -> assertThat(context).hasFailed());
        }
    }
}
