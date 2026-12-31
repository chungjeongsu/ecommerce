package com.ecommerce.project.order.internal.presentation.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.global.exception.ControllerAdvice;
import com.ecommerce.project.order.internal.application.command.CreateOrderCommand;
import com.ecommerce.project.order.internal.application.result.CreateOrderFailureResult;
import com.ecommerce.project.order.internal.application.result.CreateOrderSuccessResult;
import com.ecommerce.project.order.internal.application.usecase.CreateOrderUseCase;
import com.ecommerce.project.order.internal.exception.OrderErrorCode;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import com.ecommerce.project.product.internal.config.JacksonConfig;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(OrderController.class)
@Import({ControllerAdvice.class, JacksonConfig.class})
class OrderControllerTest {
    @Autowired MockMvc mockMvc;
    @MockitoBean CreateOrderUseCase useCase;
    @MockitoBean com.ecommerce.project.order.internal.application.usecase.CancelOrderUseCase cancel;
    private static final String VALID = "{\"buyerId\":1,\"items\":[{\"variantId\":2,\"expectedUnitPrice\":10000,\"quantity\":3}]}";

    @Test @DisplayName("주문 성공 시 외부 주문번호만 반환하고 요청을 전달한다")
    void createsOrder() throws Exception {
        // given
        UUID code = UUID.fromString("12345678-1234-1234-1234-123456789abc");
        when(useCase.execute(any())).thenReturn(new CreateOrderSuccessResult(42L, code));
        // when & then
        mockMvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.orderCode").value(code.toString()))
                .andExpect(jsonPath("$.orderId").doesNotExist()).andExpect(jsonPath("$.orderItemId").doesNotExist());
        ArgumentCaptor<CreateOrderCommand> captor = ArgumentCaptor.forClass(CreateOrderCommand.class);
        verify(useCase).execute(captor.capture());
        assertEquals(1L, captor.getValue().buyerId());
        assertEquals(new CreateOrderCommand.Item(2L, 3, 10000L), captor.getValue().items().get(0));
    }

    @Test @DisplayName("재고 부족 항목 전체를 409 응답으로 변환한다")
    void returnsAllShortages() throws Exception {
        // given
        when(useCase.execute(any())).thenReturn(new CreateOrderFailureResult(List.of(
                new CreateOrderFailureResult.Shortage(2L, "첫 상품", 3, 1),
                new CreateOrderFailureResult.Shortage(4L, "둘째 상품", 5, 0))));
        // when & then
        mockMvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.shortages.length()").value(2))
                .andExpect(jsonPath("$.shortages[0].variantId").value(2)).andExpect(jsonPath("$.shortages[0].displayName").value("첫 상품"))
                .andExpect(jsonPath("$.shortages[0].requestedQuantity").value(3)).andExpect(jsonPath("$.shortages[0].availableQuantity").value(1))
                .andExpect(jsonPath("$.shortages[1].variantId").value(4)).andExpect(jsonPath("$.shortages[1].displayName").value("둘째 상품"))
                .andExpect(jsonPath("$.shortages[1].requestedQuantity").value(5)).andExpect(jsonPath("$.shortages[1].availableQuantity").value(0));
    }

    @Test
    @DisplayName("구매자와 주문 항목의 잘못된 입력은 400을 반환한다")
    void rejectsInvalidRequests() throws Exception {
        // given
        List<String> invalid = List.of("{\"buyerId\":1,\"items\":[{\"variantId\":2,\"expectedUnitPrice\":-1,\"quantity\":1}]}", "{}", "{\"buyerId\":0,\"items\":[{\"variantId\":2,\"expectedUnitPrice\":10000,\"quantity\":1}]}",
                "{\"buyerId\":1}", "{\"buyerId\":1,\"items\":[]}", "{\"buyerId\":1,\"items\":[null]}",
                "{\"buyerId\":1,\"items\":[{}]}", "{\"buyerId\":1,\"items\":[{\"variantId\":0,\"expectedUnitPrice\":10000,\"quantity\":1}]}",
                "{\"buyerId\":1,\"items\":[{\"variantId\":2}]}", "{\"buyerId\":1,\"items\":[{\"variantId\":2,\"expectedUnitPrice\":10000,\"quantity\":0}]}",
                "{\"buyerId\":1,\"items\":[{\"variantId\":2,\"expectedUnitPrice\":10000,\"quantity\":101}]}");
        // when & then
        for (final String body : invalid) {
            mockMvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").isString());
        }
        verifyNoInteractions(useCase);
    }

    @Test @DisplayName("구매 권한 실패는 403을 반환한다")
    void mapsForbidden() throws Exception {
        // given
        when(useCase.execute(any())).thenThrow(new BusinessException(OrderErrorCode.BUYER_NOT_AUTHORIZED));
        // when & then
        mockMvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value("구매 권한이 없습니다."));
    }

    @Test @DisplayName("존재하지 않는 Variant는 404를 반환한다")
    void mapsNotFound() throws Exception {
        // given
        when(useCase.execute(any())).thenThrow(new BusinessException(ProductErrorCode.VARIANT_NOT_FOUND));
        // when & then
        mockMvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("Variant를 찾을 수 없습니다."));
    }
    @Test @DisplayName("취소 요청을 변환하고 주문번호와 상태를 반환한다")
    void cancelsOrder() throws Exception {
        // given
        UUID code = UUID.randomUUID();
        when(cancel.execute(any())).thenReturn(new com.ecommerce.project.order.internal.application.result.CancelOrderResult(code, com.ecommerce.project.order.internal.domain.OrderStatus.CANCELLED));
        // when & then
        mockMvc.perform(post("/orders/{code}/cancel", code).contentType(MediaType.APPLICATION_JSON).content("{\"buyerId\":1}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.orderCode").value(code.toString())).andExpect(jsonPath("$.status").value("CANCELLED"));
        verify(cancel).execute(new com.ecommerce.project.order.internal.application.command.CancelOrderCommand(1L, code));
    }

    @Test
    @DisplayName("취소 입력 오류는 400을 반환한다")
    void rejectsInvalidCancellation() throws Exception {
        // given
        String code = UUID.randomUUID().toString();
        // when & then
        for (final String body : List.of("{}", "{\"buyerId\":0}", "{\"buyerId\":-1}")) {
            mockMvc.perform(post("/orders/{code}/cancel", code).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").isString());
        }
        mockMvc.perform(post("/orders/bad/cancel").contentType(MediaType.APPLICATION_JSON).content("{\"buyerId\":1}")).andExpect(status().isBadRequest());
        verifyNoInteractions(cancel);
    }
    @Test @DisplayName("취소 업무 오류는 기존 메시지 형식과 상태 코드를 반환한다")
    void mapsCancellationErrors() throws Exception {
        // given
        var codes = List.of(OrderErrorCode.ORDER_NOT_FOUND, OrderErrorCode.BUYER_NOT_AUTHORIZED, OrderErrorCode.ORDER_NOT_OWNED, OrderErrorCode.ORDER_CANNOT_CANCEL);
        // when & then
        for (var error : codes) {
            doThrow(new BusinessException(error)).when(cancel).execute(any());
            mockMvc.perform(post("/orders/{code}/cancel", UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON).content("{\"buyerId\":1}"))
                    .andExpect(status().is(error.getStatus().value())).andExpect(jsonPath("$.message").value(error.getMessage()));
        }
    }
}
