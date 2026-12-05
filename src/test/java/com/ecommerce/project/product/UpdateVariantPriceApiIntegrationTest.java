package com.ecommerce.project.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
class UpdateVariantPriceApiIntegrationTest {

    private static final String PASSWORD_HASH = "$2a$10$" + "a".repeat(53);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProductRepository productRepository;

    @Test
    @DisplayName("실제 Spring 환경에서 Variant 가격을 변경하고 저장한다")
    void updates_variant_price_in_real_spring_context() throws Exception {
        // given
        User seller = saveSeller("variant-price-success@example.com");
        Product product = Product.of(seller.getId(), "Variant 상품", null);
        var variant = product.addVariant(10000, java.util.List.of());
        productRepository.saveAndFlush(product);

        // when & then
        mockMvc.perform(patch("/variants/{variantId}/price", variant.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sellerId": %d,
                                  "price": 12000
                                }
                                """.formatted(seller.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variantId").value(variant.getId()))
                .andExpect(jsonPath("$.price").value(12000))
                .andExpect(jsonPath("$.status").value("STOPPED"));

        // then
        Product foundProduct = productRepository.findById(product.getId()).orElseThrow();
        assertEquals(12000, foundProduct.getVariants().getFirst().getPrice());
    }

    @Test
    @DisplayName("실제 Spring 환경에서 존재하지 않는 Variant는 404를 반환한다")
    void rejects_missing_variant_in_real_spring_context() throws Exception {
        // given
        User seller = saveSeller("variant-price-missing@example.com");

        // when & then
        mockMvc.perform(patch("/variants/999999/price")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sellerId": %d,
                                  "price": 12000
                                }
                                """.formatted(seller.getId())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Variant를 찾을 수 없습니다."));
    }

    private User saveSeller(final String email) {
        return userRepository.saveAndFlush(
                User.of("판매자", email, PASSWORD_HASH, UserRole.SELLER));
    }
}
