package com.ecommerce.project.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
class RestoreProductApiIntegrationTest {
    private static final String PASSWORD_HASH = "$2a$10$" + "a".repeat(53);
    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private ProductRepository productRepository;

    @Test
    @DisplayName("상품 복구는 Product만 ACTIVE로 바꾸고 Variant 삭제 상태를 보존한다")
    void stops_product_without_deleting_rows() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(
                User.of("판매자", "delete-product@example.com", PASSWORD_HASH, UserRole.SELLER));
        Product product = Product.of(seller.getId(), "노트북 거치대", null);
        var option = product.addOption("색상", "빨강", "파랑");
        var variant = product.addVariant(10000, List.of(option.getOptionValues().get(0)));
        var deleted = product.addVariant(20000, List.of(option.getOptionValues().get(1)));
        product.deleteVariant(deleted);

        product.delete();
        Product saved = productRepository.saveAndFlush(product);

        // when & then
        mockMvc.perform(post("/products/{productId}/restore", saved.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d}".formatted(seller.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.productId").value(saved.getId()));
        Product found = productRepository.findForChange(saved.getId()).orElseThrow();
        assertEquals(ProductStatus.ACTIVE, found.getStatus());
        assertEquals(2, found.getVariants().size());
        assertEquals(com.ecommerce.project.product.internal.domain.VariantStatus.ACTIVE, found.getVariants().get(0).getStatus());
        assertEquals(com.ecommerce.project.product.internal.domain.VariantStatus.DELETED, found.getVariants().get(1).getStatus());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"0,400", "1,404", "2,409", "3,409", "4,409"})
    @DisplayName("복구 HTTP 요청은 입력·미존재·권한·소유권·미삭제 대상를 검증한다")
    void rejectsInvalidDeletion(int scenario, int expectedStatus) throws Exception {
        // given
        var seller = userRepository.saveAndFlush(User.of("판매자", "error-seller@example.com", PASSWORD_HASH, UserRole.SELLER));
        var other = userRepository.saveAndFlush(User.of("다른판매자", "other-seller@example.com", PASSWORD_HASH, UserRole.SELLER));
        var product = Product.of(seller.getId(), "삭제상품", null);
        var variant = product.addVariant(100, List.of());
        if (scenario != 4) product.delete();
        productRepository.saveAndFlush(product);
        if (scenario == 2) { seller.withdraw(); userRepository.saveAndFlush(seller); }
        long sellerId = scenario == 0 ? 0 : scenario == 3 ? other.getId() : seller.getId();
        long targetId = scenario == 1 ? 999999 : product.getId();
        // when & then
        mockMvc.perform(post("/products/{id}/restore", targetId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sellerId\":%d}".formatted(sellerId)))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.message").value(scenario == 0
                        ? org.hamcrest.Matchers.startsWith("sellerId ")
                        : org.hamcrest.Matchers.equalTo(switch (scenario) {
                    case 0 -> "sellerId 0보다 커야 합니다";
                    case 1 -> com.ecommerce.project.product.internal.exception.ProductErrorCode.PRODUCT_NOT_FOUND.getMessage();
                    case 2 -> com.ecommerce.project.product.internal.exception.ProductErrorCode.SELLER_NOT_AUTHORIZED.getMessage();
                    case 3 -> com.ecommerce.project.product.internal.exception.ProductErrorCode.PRODUCT_OWNER_MISMATCH.getMessage();
                    default -> com.ecommerce.project.product.internal.exception.ProductErrorCode.PRODUCT_STATUS_CHANGE_CONFLICT.getMessage();
                })));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(longs = {0L, -1L})
    @DisplayName("복구 대상 ID는 양수여야 하며 기존 HTTP 오류 계약을 유지한다")
    void rejectsNonPositiveTargetId(long targetId) throws Exception {
        // given
        String request = "{\"sellerId\":1}";
        // when & then
        mockMvc.perform(post("/products/{id}/restore", targetId)
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        com.ecommerce.project.product.internal.exception.ProductErrorCode
                                .INVALID_PRODUCT_STATUS_CHANGE_REQUEST.getMessage()));
    }
}
