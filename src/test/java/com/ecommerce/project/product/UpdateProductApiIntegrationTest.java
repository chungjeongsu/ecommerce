package com.ecommerce.project.product;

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
class UpdateProductApiIntegrationTest {

    private static final String PASSWORD_HASH = "$2a$10$" + "a".repeat(53);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProductRepository productRepository;

    @Test
    @DisplayName("실제 Spring 환경에서 상품명만 수정하고 설명은 유지한다")
    void updates_product_name_in_real_spring_context() throws Exception {
        // given
        User seller = saveSeller("seller-success@example.com");
        Product product = productRepository.saveAndFlush(Product.of(seller.getId(), "기존 상품", "기존 설명"));

        // when & then
        mockMvc.perform(patch("/products/{productId}", product.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sellerId": %d,
                                  "name": "새 상품"
                                }
                                """.formatted(seller.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productId").value(product.getId()))
                .andExpect(jsonPath("$.name").value("새 상품"))
                .andExpect(jsonPath("$.description").value("기존 설명"))
                .andExpect(jsonPath("$.status").value("STOPPED"));
    }

    @Test
    @DisplayName("실제 Spring 환경에서 다른 상품과 상품명이 중복되면 409를 반환한다")
    void rejects_duplicate_name_in_real_spring_context() throws Exception {
        // given
        User seller = saveSeller("seller-duplicate@example.com");
        Product product = productRepository.saveAndFlush(Product.of(seller.getId(), "첫 상품", null));
        productRepository.saveAndFlush(Product.of(seller.getId(), "둘째 상품", null));

        // when & then
        mockMvc.perform(patch("/products/{productId}", product.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sellerId": %d,
                                  "name": "둘째 상품"
                                }
                                """.formatted(seller.getId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("같은 판매자는 동일한 상품명을 사용할 수 없습니다."));
    }

    @Test
    @DisplayName("실제 Spring 환경에서 존재하지 않는 상품은 404를 반환한다")
    void rejects_missing_product_in_real_spring_context() throws Exception {
        // given
        User seller = saveSeller("seller-missing@example.com");

        // when & then
        mockMvc.perform(patch("/products/999999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sellerId": %d,
                                  "name": "새 상품"
                                }
                                """.formatted(seller.getId())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("상품을 찾을 수 없습니다."));
    }

    private User saveSeller(final String email) {
        return userRepository.saveAndFlush(
                User.of("판매자", email, PASSWORD_HASH, UserRole.SELLER));
    }
}
