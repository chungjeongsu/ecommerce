package com.ecommerce.project.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.project.product.internal.domain.Option;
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
class AddOptionValueApiIntegrationTest {

    private static final String PASSWORD_HASH = "$2a$10$" + "a".repeat(53);

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private ProductRepository productRepository;

    @Test
    @DisplayName("기존 옵션에 값을 추가하고 저장된 ID를 반환한다")
    void adds_value() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(
                User.of("판매자", "add-value@example.com", PASSWORD_HASH, UserRole.SELLER));
        Product product = Product.of(seller.getId(), "노트북 거치대", null);
        product.addOption("색상", "실버");
        Product saved = productRepository.saveAndFlush(product);
        Long optionId = saved.getOptions().get(0).getId();

        // when & then
        mockMvc.perform(post("/products/{productId}/options/{optionId}/values", saved.getId(), optionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"name\":\"검정\"}".formatted(seller.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.optionValueId").isNumber())
                .andExpect(jsonPath("$.name").value("검정"));

        Option updated = productRepository.findForChange(saved.getId()).orElseThrow().getOptions().get(0);
        assertEquals(2, updated.getOptionValues().size());
        assertNotNull(updated.getOptionValues().get(1).getId());
    }

    @Test
    @DisplayName("다른 상품의 옵션 ID는 404를 반환한다")
    void rejects_foreign_option() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(
                User.of("판매자", "add-value-foreign@example.com", PASSWORD_HASH, UserRole.SELLER));
        Product product = productRepository.saveAndFlush(Product.of(seller.getId(), "노트북 거치대", null));
        Product other = Product.of(seller.getId(), "무선 마우스", null);
        other.addOption("색상", "검정");
        Product savedOther = productRepository.saveAndFlush(other);

        // when & then
        mockMvc.perform(post("/products/{productId}/options/{optionId}/values",
                        product.getId(), savedOther.getOptions().get(0).getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"name\":\"실버\"}".formatted(seller.getId())))
                .andExpect(status().isNotFound());
    }
}
