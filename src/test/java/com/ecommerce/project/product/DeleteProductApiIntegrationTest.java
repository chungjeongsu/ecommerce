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
    @DisplayName("상품 삭제 요청 후 Product와 Variant 행은 남고 상품 상태만 DELETED가 된다")
    void stops_product_without_deleting_rows() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(
                User.of("판매자", "delete-product@example.com", PASSWORD_HASH, UserRole.SELLER));
        Product product = Product.of(seller.getId(), "노트북 거치대", null);
        var option = product.addOption("색상", "빨강", "파랑");
        var variant = product.addVariant(10000, List.of(option.getOptionValues().get(0)));
        var deleted = product.addVariant(20000, List.of(option.getOptionValues().get(1)));
        product.deleteVariant(deleted);

        Product saved = productRepository.saveAndFlush(product);

        // when & then
        mockMvc.perform(delete("/products/{productId}", saved.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d}".formatted(seller.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELETED"))
                .andExpect(jsonPath("$.productId").value(saved.getId()));
        Product found = productRepository.findForChange(saved.getId()).orElseThrow();
        assertEquals(ProductStatus.DELETED, found.getStatus());
        assertEquals(2, found.getVariants().size());
        assertEquals(com.ecommerce.project.product.internal.domain.VariantStatus.ACTIVE, found.getVariants().get(0).getStatus());
        assertEquals(com.ecommerce.project.product.internal.domain.VariantStatus.DELETED, found.getVariants().get(1).getStatus());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"0,400", "1,404", "2,409", "3,409", "4,409"})
    @DisplayName("삭제 HTTP 요청은 입력·미존재·권한·소유권·중복 삭제를 검증한다")
    void rejectsInvalidDeletion(int scenario, int expectedStatus) throws Exception {
        // given
        var seller = userRepository.saveAndFlush(User.of("판매자", "error-seller@example.com", PASSWORD_HASH, UserRole.SELLER));
        var other = userRepository.saveAndFlush(User.of("다른판매자", "other-seller@example.com", PASSWORD_HASH, UserRole.SELLER));
        var product = Product.of(seller.getId(), "삭제상품", null);
        var variant = product.addVariant(100, List.of());
        if (scenario == 4) product.delete();
        productRepository.saveAndFlush(product);
        if (scenario == 2) { seller.withdraw(); userRepository.saveAndFlush(seller); }
        long sellerId = scenario == 0 ? 0 : scenario == 3 ? other.getId() : seller.getId();
        long targetId = scenario == 1 ? 999999 : product.getId();
        // when & then
        mockMvc.perform(delete("/products/{id}", targetId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sellerId\":%d}".formatted(sellerId)))
                .andExpect(status().is(expectedStatus));
    }
}
