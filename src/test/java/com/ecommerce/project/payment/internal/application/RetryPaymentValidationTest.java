package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.order.api.GetPaymentOrderApi;
import com.ecommerce.project.payment.internal.application.command.RetryPaymentCommand;
import com.ecommerce.project.payment.internal.application.usecase.RetryPaymentUseCase;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import com.ecommerce.project.user.api.AuthorizeBuyerApi;
import jakarta.validation.ConstraintViolationException;
import java.time.Clock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

@SpringJUnitConfig(RetryPaymentValidationTest.Config.class)
class RetryPaymentValidationTest {
    @Autowired RetryPaymentUseCase retry;
    @Autowired AuthorizeBuyerApi buyers;
    @Autowired GetPaymentOrderApi orders;
    @Autowired PaymentRepository payments;
    @Autowired Clock clock;

    @Test
    @DisplayName("null 재시도 Command는 협력 객체 호출 전에 거부한다")
    void rejectsNullCommand() {
        // given
        RetryPaymentCommand command = null;
        assertThat(AopUtils.isAopProxy(retry)).isTrue();

        // when
        var exception = catchThrowableOfType(ConstraintViolationException.class,
                () -> retry.execute(command));

        // then
        assertThat(exception).isNotNull();
        assertThat(exception.getConstraintViolations()).singleElement().satisfies(violation -> {
            assertThat(violation.getInvalidValue()).isNull();
            assertThat(violation.getPropertyPath().toString()).endsWith("command");
        });
        verifyNoInteractions(buyers, orders, payments, clock);
    }

    @ParameterizedTest
    @CsvSource(value = {
            "null, 10, buyerId", "0, 10, buyerId", "-1, 10, buyerId",
            "1, null, paymentId", "1, 0, paymentId", "1, -1, paymentId"
    }, nullValues = "null")
    @DisplayName("구매자와 결제 식별자는 필수 양수이며 잘못된 입력은 협력 객체 호출 전에 거부한다")
    void rejectsInvalidIdentifier(Long buyerId, Long paymentId, String field) {
        // given
        var command = new RetryPaymentCommand(buyerId, paymentId);
        assertThat(AopUtils.isAopProxy(retry)).isTrue();

        // when
        var exception = catchThrowableOfType(ConstraintViolationException.class,
                () -> retry.execute(command));

        // then
        assertThat(exception).isNotNull();
        assertThat(exception.getConstraintViolations()).singleElement().satisfies(violation -> {
            assertThat(violation.getInvalidValue()).isEqualTo(field.equals("buyerId") ? buyerId : paymentId);
            assertThat(violation.getPropertyPath().toString()).endsWith("command." + field);
        });
        verifyNoInteractions(buyers, orders, payments, clock);
    }

    @Configuration(proxyBeanMethods = false)
    @Import(RetryPaymentUseCaseImpl.class)
    static class Config {
        @Bean com.ecommerce.project.inventory.api.GetOrderReservationStatusApi reservations() {
            return mock(com.ecommerce.project.inventory.api.GetOrderReservationStatusApi.class);
        }

        @Bean
        static MethodValidationPostProcessor methodValidationPostProcessor() {
            return new MethodValidationPostProcessor();
        }

        @Bean AuthorizeBuyerApi buyers() { return mock(AuthorizeBuyerApi.class); }
        @Bean GetPaymentOrderApi orders() { return mock(GetPaymentOrderApi.class); }
        @Bean PaymentRepository payments() { return mock(PaymentRepository.class); }
        @Bean Clock clock() { return mock(Clock.class); }
    }
}
