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
    private static final String VALID = "{\"buyerId\":1,\"items\":[{\"variantId\":2,\"quantity\":3}]}";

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
        assertEquals(new CreateOrderCommand.Item(2L, 3), captor.getValue().items().get(0));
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

    @Test @DisplayName("구매자와 주문 항목의 잘못된 입력은 400을 반환한다")
    void rejectsInvalidRequests() throws Exception {
        // given
        List<String> invalid = List.of("{}", "{\"buyerId\":0,\"items\":[{\"variantId\":2,\"quantity\":1}]}",
                "{\"buyerId\":1}", "{\"buyerId\":1,\"items\":[]}", "{\"buyerId\":1,\"items\":[null]}",
                "{\"buyerId\":1,\"items\":[{}]}", "{\"buyerId\":1,\"items\":[{\"variantId\":0,\"quantity\":1}]}",
                "{\"buyerId\":1,\"items\":[{\"variantId\":2}]}", "{\"buyerId\":1,\"items\":[{\"variantId\":2,\"quantity\":0}]}",
                "{\"buyerId\":1,\"items\":[{\"variantId\":2,\"quantity\":101}]}");
        // when & then
        for (String body : invalid) {
            mockMvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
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
}
