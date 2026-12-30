package com.ecommerce.project.product;
import com.ecommerce.project.support.MySqlSpringBootTest;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@MySqlSpringBootTest
@AutoConfigureMockMvc
class ChangeVariantStatusApiIntegrationTest {
    @Autowired MockMvc mockMvc;
    @Test
    @DisplayName("구 판매 상태 변경 HTTP 계약은 제거되어 404를 반환한다")
    void removedSalesStatusRoute() throws Exception {
        // given
        // when & then
        mockMvc.perform(patch("/variants/10/status")).andExpect(status().isNotFound());
    }
}
