package com.ecommerce.project.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
class CreateProductApiIntegrationTest {

    private static final String PASSWORD_HASH = "$2a$10$" + "a".repeat(53);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProductRepository productRepository;

    @Test
    @DisplayName("활성 판매자가 상품을 등록하면 중지 상태로 저장하고 201을 반환한다")
    void creates_product_for_active_seller() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(
                User.of("판매자", "create-seller@example.com", PASSWORD_HASH, UserRole.SELLER));

        // when & then
        mockMvc.perform(post("/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sellerId":%d,"name":" 노트북 거치대 ","description":" 알루미늄 거치대 "}
                                """.formatted(seller.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.productId").isNumber())
                .andExpect(jsonPath("$.sellerId").value(seller.getId()))
                .andExpect(jsonPath("$.name").value("노트북 거치대"))
                .andExpect(jsonPath("$.description").value("알루미늄 거치대"))
                .andExpect(jsonPath("$.status").value("STOPPED"));

        Product saved = productRepository.findBySellerIdAndName(seller.getId(), "노트북 거치대").orElseThrow();
        assertEquals("알루미늄 거치대", saved.getDescription());
    }

    @Test
    @DisplayName("같은 판매자의 상품명이 중복되면 409를 반환하고 추가 저장하지 않는다")
    void rejects_duplicate_product_name() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(
                User.of("판매자", "create-duplicate@example.com", PASSWORD_HASH, UserRole.SELLER));
        productRepository.saveAndFlush(Product.of(seller.getId(), "노트북 거치대", null));
        long productCount = productRepository.count();

        // when & then
        mockMvc.perform(post("/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sellerId":%d,"name":" 노트북 거치대 "}
                                """.formatted(seller.getId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("같은 판매자는 동일한 상품명을 사용할 수 없습니다."));

        assertEquals(productCount, productRepository.count());
    }

    @Test
    @DisplayName("구매자는 상품을 등록할 수 없다")
    void rejects_buyer() throws Exception {
        // given
        User buyer = userRepository.saveAndFlush(
                User.of("구매자", "create-buyer@example.com", PASSWORD_HASH, UserRole.BUYER));

        // when & then
        mockMvc.perform(post("/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sellerId":%d,"name":"노트북 거치대"}
                                """.formatted(buyer.getId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("활성 판매자만 상품을 등록할 수 있습니다."));

        assertTrue(productRepository.findBySellerIdAndName(buyer.getId(), "노트북 거치대").isEmpty());
    }
}
