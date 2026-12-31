package com.ecommerce.project.inventory;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.project.global.exception.ControllerAdvice;
import com.ecommerce.project.inventory.internal.application.usecase.CloseInventoryUseCase;
import com.ecommerce.project.inventory.internal.application.usecase.CreateInventoryUseCase;
import com.ecommerce.project.inventory.internal.application.usecase.ResumeInventoryUseCase;
import com.ecommerce.project.inventory.internal.application.usecase.UpdateInventoryUseCase;
import com.ecommerce.project.inventory.internal.presentation.controller.InventoryController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(InventoryController.class)
@ContextConfiguration(classes = {InventoryController.class, ControllerAdvice.class})
class InventoryRequestValidationTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    CloseInventoryUseCase closeInventoryUseCase;

    @MockitoBean
    ResumeInventoryUseCase resumeInventoryUseCase;

    @MockitoBean
    CreateInventoryUseCase createInventoryUseCase;

    @MockitoBean
    UpdateInventoryUseCase updateInventoryUseCase;

    @ParameterizedTest
    @CsvSource({"close,0", "close,-1", "resume,0", "resume,-1"})
    @DisplayName("판매 중지·재개 경로의 0과 음수 Variant ID는 400을 반환한다")
    void rejectsInvalidVariantId(final String action, final long variantId) throws Exception {
        // given
        String body = "{\"sellerId\":1}";

        // when & then
        mvc.perform(patch("/variants/{variantId}/inventory/{action}", variantId, action)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(closeInventoryUseCase, resumeInventoryUseCase);
    }

    @ParameterizedTest
    @CsvSource({"close,{}", "close,{\"sellerId\":0}", "close,{\"sellerId\":-1}",
            "resume,{}", "resume,{\"sellerId\":0}", "resume,{\"sellerId\":-1}"})
    @DisplayName("판매 중지·재개 본문의 판매자 ID 누락과 0·음수는 400을 반환한다")
    void rejectsInvalidSellerId(final String action, final String body) throws Exception {
        // given
        long variantId = 1L;

        // when & then
        mvc.perform(patch("/variants/{variantId}/inventory/{action}", variantId, action)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(closeInventoryUseCase, resumeInventoryUseCase);
    }
}
