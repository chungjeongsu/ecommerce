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
class AddVariantApiIntegrationTest {
    private static final String PASSWORD_HASH = "$2a$10$" + "a".repeat(53);
    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private ProductRepository productRepository;

    @Test
    @DisplayName("상품 옵션값 조합으로 STOPPED Variant를 저장하고 ID를 반환한다")
    void adds_variant() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(
                User.of("판매자", "add-variant@example.com", PASSWORD_HASH, UserRole.SELLER));
        Product product = Product.of(seller.getId(), "노트북 거치대", null);
        product.addOption("Color", "Silver");
        Product saved = productRepository.saveAndFlush(product);
        Long valueId = saved.getOptions().get(0).getOptionValues().get(0).getId();

        // when & then
        mockMvc.perform(post("/products/{productId}/variants", saved.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"price\":10000,\"optionValueIds\":[%d]}"
                                .formatted(seller.getId(), valueId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.variantId").isNumber())
                .andExpect(jsonPath("$.status").value("STOPPED"));
        assertEquals(1, productRepository.findForChange(saved.getId()).orElseThrow().getVariants().size());
    }
}
