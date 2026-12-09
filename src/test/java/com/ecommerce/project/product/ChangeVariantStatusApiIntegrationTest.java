package com.ecommerce.project.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.VariantStatus;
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
class ChangeVariantStatusApiIntegrationTest {

    private static final String PASSWORD_HASH = "$2a$10$" + "a".repeat(53);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProductRepository productRepository;

    @Test
    @DisplayName("실제 Spring 환경에서 STOPPED Variant를 ACTIVE로 변경하고 저장한다")
    void activates_variant_in_real_spring_context() throws Exception {
        // given
        User seller = saveSeller("variant-status-active@example.com");
        Product product = Product.of(seller.getId(), "Status Item", null);
        var variant = product.addVariant(10000, java.util.List.of());
        productRepository.saveAndFlush(product);

        // when & then
        mockMvc.perform(patch("/variants/{variantId}/status", variant.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sellerId": %d,
                                  "status": "ACTIVE"
                                }
                                """.formatted(seller.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variantId").value(variant.getId()))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        Product foundProduct = productRepository.findById(product.getId()).orElseThrow();
        assertEquals(VariantStatus.ACTIVE, foundProduct.getVariants().getFirst().getStatus());
    }

    @Test
    @DisplayName("실제 Spring 환경에서 ACTIVE Variant를 STOPPED로 변경하고 저장한다")
    void stops_variant_in_real_spring_context() throws Exception {
        // given
        User seller = saveSeller("variant-status-stopped@example.com");
        Product product = Product.of(seller.getId(), "Status Item", null);
        var variant = product.addVariant(10000, java.util.List.of());
        product.activateVariant(variant);
        productRepository.saveAndFlush(product);

        // when & then
        mockMvc.perform(patch("/variants/{variantId}/status", variant.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sellerId": %d,
                                  "status": "STOPPED"
                                }
                                """.formatted(seller.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variantId").value(variant.getId()))
                .andExpect(jsonPath("$.status").value("STOPPED"));

        Product foundProduct = productRepository.findById(product.getId()).orElseThrow();
        assertEquals(VariantStatus.STOPPED, foundProduct.getVariants().getFirst().getStatus());
    }

    @Test
    @DisplayName("실제 Spring 환경에서 존재하지 않는 Variant는 404를 반환한다")
    void rejects_missing_variant_in_real_spring_context() throws Exception {
        // given
        User seller = saveSeller("variant-status-missing@example.com");

        // when & then
        mockMvc.perform(patch("/variants/999999/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sellerId": %d,
                                  "status": "ACTIVE"
                                }
                                """.formatted(seller.getId())))
                .andExpect(status().isNotFound());
    }

    private User saveSeller(final String email) {
        return userRepository.saveAndFlush(
                User.of("seller", email, PASSWORD_HASH, UserRole.SELLER));
    }
}
