package com.ecommerce.project.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.persist.UserRepository;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@MySqlSpringBootTest
@AutoConfigureMockMvc
@Transactional
class AddOptionApiIntegrationTest {

    private static final String PASSWORD_HASH = "$2a$10$" + "a".repeat(53);

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private ProductRepository productRepository;

    @Test
    @DisplayName("옵션과 첫 옵션값을 함께 저장하고 생성된 ID를 반환한다")
    void adds_option_with_values() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(
                User.of("판매자", "add-option@example.com", PASSWORD_HASH, UserRole.SELLER));
        Product product = productRepository.saveAndFlush(Product.of(seller.getId(), "노트북 거치대", null));

        // when & then
        mockMvc.perform(post("/products/{productId}/options", product.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sellerId":%d,"name":"색상","values":["실버","검정"]}
                                """.formatted(seller.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.optionId").isNumber())
                .andExpect(jsonPath("$.values[0].optionValueId").isNumber())
                .andExpect(jsonPath("$.values[1].name").value("검정"));

        // then
        Product saved = productRepository.findForChange(product.getId()).orElseThrow();
        assertEquals(1, saved.getOptions().size());
        assertEquals(2, saved.getOptions().get(0).getOptionValues().size());
    }

    @Test
    @DisplayName("중복된 옵션값을 요청하면 아무 옵션도 저장하지 않는다")
    void rejects_duplicate_values_atomically() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(
                User.of("판매자", "add-option-duplicate@example.com", PASSWORD_HASH, UserRole.SELLER));
        Product product = productRepository.saveAndFlush(Product.of(seller.getId(), "노트북 거치대", null));

        // when & then
        mockMvc.perform(post("/products/{productId}/options", product.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sellerId":%d,"name":"색상","values":["Silver","SILVER"]}
                                """.formatted(seller.getId())))
                .andExpect(status().isConflict());

        // then
        assertEquals(0, productRepository.findForChange(product.getId()).orElseThrow().getOptions().size());
    }
}
