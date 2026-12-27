package com.ecommerce.project.payment.internal.presentation.controller;

import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.ecommerce.project.global.exception.*;
import com.ecommerce.project.payment.internal.application.command.RetryPaymentCommand;
import com.ecommerce.project.payment.internal.application.result.RetryPaymentResult;
import com.ecommerce.project.payment.internal.application.usecase.RetryPaymentUseCase;
import com.ecommerce.project.payment.internal.exception.PaymentException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.*;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class RetryPaymentControllerTest {
    @Test
    @DisplayName("재시도는 201과 새 식별자를 반환하고 멱등키를 노출하지 않는다")
    void creates() throws Exception {
        // given
        var useCase = mock(RetryPaymentUseCase.class);
        when(useCase.execute(any())).thenReturn(new RetryPaymentResult(501L, "new-pg-order", 100, LocalDateTime.of(2026, 1, 1, 1, 0)));
        var mvc = MockMvcBuilders.standaloneSetup(new RetryPaymentController(useCase)).build();
        // when & then
        mvc.perform(post("/payments/500/retry").contentType(MediaType.APPLICATION_JSON).content("{\"buyerId\":1,\"amount\":999}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.paymentId").value(501))
                .andExpect(jsonPath("$.pgOrderId").value("new-pg-order"))
                .andExpect(jsonPath("$.amount").value(100))
                .andExpect(jsonPath("$.expiresAt").value("2026-01-01T01:00:00"))
                .andExpect(jsonPath("$.pgApprovalIdempotencyKey").doesNotExist());
        verify(useCase).execute(new RetryPaymentCommand(1L, 500L));
    }

    @Test
    @DisplayName("재시도 오류는 404와 403과 409 응답으로 변환한다")
    void errors() throws Exception {
        // given
        var useCase = mock(RetryPaymentUseCase.class);
        var mvc = MockMvcBuilders.standaloneSetup(new RetryPaymentController(useCase)).setControllerAdvice(new ControllerAdvice()).build();
        // when & then
        for (var code : new PaymentException[]{PaymentException.NOT_FOUND, PaymentException.FORBIDDEN, PaymentException.CONFLICT}) {
            doThrow(new BusinessException(code)).when(useCase).execute(any());
            mvc.perform(post("/payments/500/retry").contentType(MediaType.APPLICATION_JSON).content("{\"buyerId\":1}"))
                    .andExpect(status().is(code.getStatus().value())).andExpect(jsonPath("$.message").value(code.getMessage()));
        }
    }

    @Test
    @DisplayName("구매자 식별자가 없거나 양수가 아니면 요청을 거부한다")
    void invalid() throws Exception {
        // given
        var useCase = mock(RetryPaymentUseCase.class);
        var mvc = MockMvcBuilders.standaloneSetup(new RetryPaymentController(useCase)).setControllerAdvice(new ControllerAdvice()).build();
        // when & then
        for (var body : new String[]{"{}", "{\"buyerId\":0}", "{\"buyerId\":-1}"}) {
            mvc.perform(post("/payments/500/retry").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(useCase);
    }
}
