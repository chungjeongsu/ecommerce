package com.ecommerce.project.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.ecommerce.project.order.internal.config.OrderProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;

class ClockConfigTest {
    @Test
    @DisplayName("주문과 결제 설정을 함께 로딩하면 시스템 시간대의 공통 Clock을 모호함 없이 주입한다")
    void injects_shared_clock_with_module_configurations() {
        // given
        new ApplicationContextRunner()
                .withUserConfiguration(ModuleConfigurations.class, ClockConsumer.class)
                .withPropertyValues(
                        "order.expiration-duration=45m",
                        "payment.toss.secret-key=test_sk_local_dummy")
                .run(context -> {
                    // when
                    assertThat(context).hasNotFailed().hasSingleBean(Clock.class);
                    Clock clock = context.getBean(Clock.class);
                    ClockConsumer consumer = context.getBean(ClockConsumer.class);
                    // then
                    assertThat(consumer.clock()).isSameAs(clock);
                    assertThat(clock.getZone()).isEqualTo(ZoneId.systemDefault());
                    assertThat(context.getBean(OrderProperties.class).expirationDuration())
                            .isEqualTo(Duration.ofMinutes(45));
                });
    }

    @Configuration(proxyBeanMethods = false)
    @ComponentScan(basePackages = {
            "com.ecommerce.project.global.config",
            "com.ecommerce.project.order.internal.config",
            "com.ecommerce.project.payment.internal.config"
    }, useDefaultFilters = false, includeFilters = @ComponentScan.Filter(
            type = FilterType.ANNOTATION, classes = Configuration.class),
            excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                    classes = ModuleConfigurations.class))
    static class ModuleConfigurations {
    }

    record ClockConsumer(Clock clock) {
    }
}
