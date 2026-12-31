package com.ecommerce.project.payment.internal.presentation.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.global.exception.ControllerAdvice;
import com.ecommerce.project.payment.internal.application.command.CreatePaymentCommand;
import com.ecommerce.project.payment.internal.application.result.CreatePaymentResult;
import com.ecommerce.project.payment.internal.application.usecase.CreatePaymentUseCase;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import com.ecommerce.project.payment.internal.exception.PaymentException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class CreatePaymentControllerTest {
    @Test
    @DisplayName("결제 생성 응답에는 공개 식별자와 기한만 포함한다")
    void created() throws Exception {
        // given
        var useCase = mock(CreatePaymentUseCase.class);
        when(useCase.execute(any())).thenReturn(new CreatePaymentResult(3L, 2L, 100L, PaymentStatus.READY, "pg-id", LocalDateTime.of(2026, 1, 1, 1, 0)));
        var mvc = MockMvcBuilders.standaloneSetup(new CreatePaymentController(useCase)).setControllerAdvice(new ControllerAdvice()).build();
        // when & then
        mvc.perform(post("/payments").contentType(MediaType.APPLICATION_JSON).content("{\"buyerId\":1,\"orderId\":2,\"amount\":100}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentId").value(3))
                .andExpect(jsonPath("$.orderId").value(2))
                .andExpect(jsonPath("$.amount").value(100))
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.pgOrderId").value("pg-id"))
                .andExpect(jsonPath("$.expiresAt").value("2026-01-01T01:00:00"))
                .andExpect(jsonPath("$.pgApprovalIdempotencyKey").doesNotExist());
        verify(useCase).execute(new CreatePaymentCommand(1L, 2L, 100L));
    }

    @Test
    @DisplayName("유효하지 않은 요청은 거부한다")
    void invalid() throws Exception {
        // given
        var useCase = mock(CreatePaymentUseCase.class);
        var mvc = MockMvcBuilders.standaloneSetup(new CreatePaymentController(useCase)).setControllerAdvice(new ControllerAdvice()).build();
        // when & then
        for (var body : new String[]{"{}", "{\"orderId\":2,\"amount\":100}", "{\"buyerId\":1,\"amount\":100}",
                "{\"buyerId\":1,\"orderId\":2}", "{\"buyerId\":0,\"orderId\":2,\"amount\":100}",
                "{\"buyerId\":-1,\"orderId\":2,\"amount\":100}", "{\"buyerId\":1,\"orderId\":0,\"amount\":100}",
                "{\"buyerId\":1,\"orderId\":-1,\"amount\":100}", "{\"buyerId\":1,\"orderId\":2,\"amount\":-1}"}) {
            mvc.perform(post("/payments").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(useCase);
    }

    @Test
    @DisplayName("없는 주문은 404로 응답한다")
    void notFound() throws Exception {
        var useCase = mock(CreatePaymentUseCase.class);
        when(useCase.execute(any())).thenThrow(new BusinessException(notFoundCode()));
        var mvc = MockMvcBuilders.standaloneSetup(new CreatePaymentController(useCase)).setControllerAdvice(new ControllerAdvice()).build();
        mvc.perform(post("/payments").contentType(MediaType.APPLICATION_JSON).content("{\"buyerId\":1,\"orderId\":2,\"amount\":100}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("주문 상태, 금액 또는 결제 완료 충돌은 409로 응답한다")
    void conflict() throws Exception {
        var useCase = mock(CreatePaymentUseCase.class);
        when(useCase.execute(any())).thenThrow(new BusinessException(PaymentException.CONFLICT));
        var mvc = MockMvcBuilders.standaloneSetup(new CreatePaymentController(useCase)).setControllerAdvice(new ControllerAdvice()).build();
        mvc.perform(post("/payments").contentType(MediaType.APPLICATION_JSON).content("{\"buyerId\":1,\"orderId\":2,\"amount\":100}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("권한 거부는 403으로 응답한다")
    void forbidden() throws Exception {
        // given
        var useCase = mock(CreatePaymentUseCase.class);
        when(useCase.execute(any())).thenThrow(new BusinessException(PaymentException.FORBIDDEN));
        var mvc = MockMvcBuilders.standaloneSetup(new CreatePaymentController(useCase)).setControllerAdvice(new ControllerAdvice()).build();
        // when & then
        mvc.perform(post("/payments").contentType(MediaType.APPLICATION_JSON).content("{\"buyerId\":1,\"orderId\":2,\"amount\":100}"))
                .andExpect(status().isForbidden());
    }
    private static com.ecommerce.project.global.exception.ErrorCode notFoundCode() {
        return new com.ecommerce.project.global.exception.ErrorCode() {
            public org.springframework.http.HttpStatus getStatus() { return org.springframework.http.HttpStatus.NOT_FOUND; }
            public String getMessage() { return "주문을 찾을 수 없습니다"; }
        };
    }
}
