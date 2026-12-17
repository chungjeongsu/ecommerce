package com.ecommerce.project.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.persist.UserRepository;
import jakarta.transaction.Transactional;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@MySqlSpringBootTest
@AutoConfigureMockMvc
@Transactional
class DeleteProductApiIntegrationTest {
    private static final String PASSWORD_HASH = "$2a$10$" + "a".repeat(53);
    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private ProductRepository productRepository;

    @Test
    @DisplayName("상품 삭제 요청 후 Product와 Variant 행은 남고 상품 상태만 STOPPED가 된다")
    void stops_product_without_deleting_rows() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(
                User.of("판매자", "delete-product@example.com", PASSWORD_HASH, UserRole.SELLER));
        Product product = Product.of(seller.getId(), "노트북 거치대", null);
        var variant = product.addVariant(10000, List.of());
        product.activateVariant(variant);
        product.changeStatus(ProductStatus.ON_SALE);
        Product saved = productRepository.saveAndFlush(product);

        // when & then
        mockMvc.perform(delete("/products/{productId}", saved.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d}".formatted(seller.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("STOPPED"));
        Product found = productRepository.findForChange(saved.getId()).orElseThrow();
        assertEquals(ProductStatus.STOPPED, found.getStatus());
        assertEquals(1, found.getVariants().size());
    }
}
