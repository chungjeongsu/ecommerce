package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.order.api.GetPaymentOrderApi;
import com.ecommerce.project.payment.internal.application.command.RecoverPaymentCommand;
import com.ecommerce.project.payment.internal.application.usecase.RecoverPaymentUseCase;
import com.ecommerce.project.payment.internal.infra.client.PgClient;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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

@SpringJUnitConfig(RecoverPaymentValidationTest.Config.class)
class RecoverPaymentValidationTest {
    @Autowired RecoverPaymentUseCase recover;
    @Autowired PaymentRepository payments;
    @Autowired GetPaymentOrderApi orders;
    @Autowired ApprovePaymentUseCaseImpl approval;
    @Autowired PgClient pg;

    @Test
    @DisplayName("null 복구 Command는 협력 객체 호출 전에 필수 입력 검증으로 거부한다")
    void rejectsNullCommand() {
        // given
        RecoverPaymentCommand command = null;

        // when
        var exception = catchThrowableOfType(ConstraintViolationException.class,
                () -> recover.execute(command));

        // then
        assertThat(exception).isNotNull();
        assertThat(exception.getConstraintViolations()).singleElement().satisfies(violation -> {
            assertThat(violation.getInvalidValue()).isNull();
            assertThat(violation.getPropertyPath().toString()).endsWith("command");
        });
        verifyNoInteractions(payments, orders, approval, pg);
    }

    @Test
    @DisplayName("결제 ID가 없는 복구 Command는 내부 필수값 검증으로 저장소와 PG 호출 전에 거부한다")
    void rejectsMissingPaymentId() {
        // given
        var command = new RecoverPaymentCommand(null);

        // when
        var exception = catchThrowableOfType(ConstraintViolationException.class,
                () -> recover.execute(command));

        // then
        assertThat(exception).isNotNull();
        assertThat(exception.getConstraintViolations()).singleElement().satisfies(violation -> {
            assertThat(violation.getInvalidValue()).isNull();
            assertThat(violation.getPropertyPath().toString()).endsWith("command.paymentId");
        });
        verifyNoInteractions(payments, orders, approval, pg);
    }

    @Configuration(proxyBeanMethods = false)
    @Import({RecoverPaymentUseCaseFacade.class, RecoverPaymentUseCaseImpl.class})
    static class Config {
        @Bean
        static MethodValidationPostProcessor methodValidationPostProcessor() {
            return new MethodValidationPostProcessor();
        }

        @Bean PaymentRepository payments() { return mock(PaymentRepository.class); }
        @Bean GetPaymentOrderApi orders() { return mock(GetPaymentOrderApi.class); }
        @Bean ApprovePaymentUseCaseImpl approval() { return mock(ApprovePaymentUseCaseImpl.class); }
        @Bean PgClient pg() { return mock(PgClient.class); }
    }
}
