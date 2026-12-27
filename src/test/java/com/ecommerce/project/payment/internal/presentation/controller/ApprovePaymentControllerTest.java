package com.ecommerce.project.payment.internal.presentation.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.global.exception.ControllerAdvice;
import com.ecommerce.project.payment.internal.application.result.ApprovePaymentResult;
import com.ecommerce.project.payment.internal.application.usecase.ApprovePaymentUseCase;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import com.ecommerce.project.payment.internal.exception.PaymentException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class ApprovePaymentControllerTest {
    @Test
    @DisplayName("승인 상태별 HTTP 코드와 공개 응답만 반환한다")
    void responses() throws Exception {
        // given
        var useCase = mock(ApprovePaymentUseCase.class);
        var mvc = MockMvcBuilders.standaloneSetup(new ApprovePaymentController(useCase)).setControllerAdvice(new ControllerAdvice()).build();
        for (var state : new PaymentStatus[]{PaymentStatus.DONE, PaymentStatus.ABORTED, PaymentStatus.EXPIRED, PaymentStatus.UNKNOWN, PaymentStatus.IN_PROGRESS}) {
            when(useCase.execute(any())).thenReturn(new ApprovePaymentResult(3L, 2L, 100L, state));
            // when & then
            mvc.perform(post("/payments/3/approve").contentType(MediaType.APPLICATION_JSON).content("{\"buyerId\":1,\"pgPaymentKey\":\"key\"}"))
                .andExpect(status().is(state == PaymentStatus.UNKNOWN || state == PaymentStatus.IN_PROGRESS ? 202 : 200))
                .andExpect(jsonPath("$.paymentId").value(3)).andExpect(jsonPath("$.orderId").value(2))
                .andExpect(jsonPath("$.amount").value(100)).andExpect(jsonPath("$.status").value(state.name()))
                .andExpect(jsonPath("$.pgPaymentKey").doesNotExist()).andExpect(jsonPath("$.pgApprovalIdempotencyKey").doesNotExist());
        }
        verify(useCase, times(5)).execute(new com.ecommerce.project.payment.internal.application.command.ApprovePaymentCommand(3L, 1L, "key"));
    }

    @Test
    @DisplayName("유효하지 않은 요청은 거부한다")
    void invalid() throws Exception {
        // given
        var useCase = mock(ApprovePaymentUseCase.class);
        var mvc = MockMvcBuilders.standaloneSetup(new ApprovePaymentController(useCase)).setControllerAdvice(new ControllerAdvice()).build();
        // when & then
        for (var body : new String[]{"{}", "{\"buyerId\":1}", "{\"pgPaymentKey\":\"key\"}", "{\"buyerId\":0,\"pgPaymentKey\":\"key\"}", "{\"buyerId\":1,\"pgPaymentKey\":\" \"}", "{\"buyerId\":1,\"pgPaymentKey\":\"" + "x".repeat(201) + "\"}"}) {
            mvc.perform(post("/payments/3/approve").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
        for (var id : new String[]{"0", "-1", "abc"}) {
            mvc.perform(post("/payments/"+id+"/approve").contentType(MediaType.APPLICATION_JSON).content("{\"buyerId\":1,\"pgPaymentKey\":\"key\"}")).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(useCase);
    }

    @Test
    @DisplayName("없는 결제는 404로 응답한다")
    void notFound() throws Exception {
        var useCase = mock(ApprovePaymentUseCase.class);
        when(useCase.execute(any())).thenThrow(new BusinessException(PaymentException.NOT_FOUND));
        var mvc = MockMvcBuilders.standaloneSetup(new ApprovePaymentController(useCase)).setControllerAdvice(new ControllerAdvice()).build();
        mvc.perform(post("/payments/3/approve").contentType(MediaType.APPLICATION_JSON).content("{\"buyerId\":1,\"pgPaymentKey\":\"key\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("주문 상태, 금액 또는 결제 완료 충돌은 409로 응답한다")
    void conflict() throws Exception {
        var useCase = mock(ApprovePaymentUseCase.class);
        when(useCase.execute(any())).thenThrow(new BusinessException(PaymentException.CONFLICT));
        var mvc = MockMvcBuilders.standaloneSetup(new ApprovePaymentController(useCase)).setControllerAdvice(new ControllerAdvice()).build();
        mvc.perform(post("/payments/3/approve").contentType(MediaType.APPLICATION_JSON).content("{\"buyerId\":1,\"pgPaymentKey\":\"key\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("권한 거부는 403으로 응답한다")
    void forbidden() throws Exception {
        // given
        var useCase = mock(ApprovePaymentUseCase.class);
        when(useCase.execute(any())).thenThrow(new BusinessException(PaymentException.FORBIDDEN));
        var mvc = MockMvcBuilders.standaloneSetup(new ApprovePaymentController(useCase)).setControllerAdvice(new ControllerAdvice()).build();
        // when & then
        mvc.perform(post("/payments/3/approve").contentType(MediaType.APPLICATION_JSON).content("{\"buyerId\":1,\"pgPaymentKey\":\"key\"}"))
                .andExpect(status().isForbidden());
    }
}
