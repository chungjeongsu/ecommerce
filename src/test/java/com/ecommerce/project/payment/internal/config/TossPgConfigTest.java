package com.ecommerce.project.payment.internal.config;

import com.ecommerce.project.payment.internal.infra.client.PgClient;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.*;

class TossPgConfigTest {
    final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(TossPgConfig.class);

    @Test
    @DisplayName("실제 PG Bean 하나와 기본 제한 시간을 구성하며 키를 문자열에서 숨긴다")
    void configured() {
        // given
        var context = runner.withPropertyValues("payment.toss.secret-key=test-secret");
        // when & then
        context.run(ctx -> {
            assertThat(ctx).hasSingleBean(PgClient.class);
            var properties = ctx.getBean(TossPgProperties.class);
            assertThat(properties.connectTimeout()).isEqualTo(java.time.Duration.ofSeconds(3));
            assertThat(properties.responseTimeout()).isEqualTo(java.time.Duration.ofSeconds(10));
            assertThat(properties.baseUrl().toString()).isEqualTo("https://api.tosspayments.com");
            assertThat(properties.toString()).doesNotContain("test-secret");
        });
    }

    @Test
    @DisplayName("환경별 주소와 연결 및 응답 제한 시간을 바인딩한다")
    void customConfiguration() {
        // given
        var context = runner.withPropertyValues("payment.toss.secret-key=test-secret",
                "payment.toss.base-url=http://localhost:12345",
                "payment.toss.connect-timeout=250ms", "payment.toss.response-timeout=750ms");
        // when & then
        context.run(ctx -> {
            assertThat(ctx).hasSingleBean(PgClient.class);
            var properties = ctx.getBean(TossPgProperties.class);
            assertThat(properties.baseUrl().toString()).isEqualTo("http://localhost:12345");
            assertThat(properties.connectTimeout()).isEqualTo(java.time.Duration.ofMillis(250));
            assertThat(properties.responseTimeout()).isEqualTo(java.time.Duration.ofMillis(750));
        });
    }

    @Test
    @DisplayName("시크릿 키가 없으면 기동을 거절한다")
    void missingKey() {
        // given
        var context = runner;
        // when & then
        context.run(ctx -> assertThat(ctx).hasFailed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0ms", "-1s", "1ns"})
    @DisplayName("무한 대기가 될 수 있는 제한 시간을 거절한다")
    void invalidTimeout(String timeout) {
        // given
        var context = runner.withPropertyValues("payment.toss.secret-key=test-secret", "payment.toss.response-timeout=" + timeout);
        // when & then
        context.run(ctx -> assertThat(ctx).hasFailed());
    }
}
