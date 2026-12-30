package com.ecommerce.project.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.VariantStatus;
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
class RestoreVariantApiIntegrationTest {
    private static final String PASSWORD_HASH = "$2a$10$" + "a".repeat(53);
    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private InventoryRepository inventoryRepository;

    @Test
    @DisplayName("Variant 복구는 Inventory CLOSED를 보존한다")
    void stops_variant_and_inventory() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(
                User.of("판매자", "delete-variant@example.com", PASSWORD_HASH, UserRole.SELLER));
        Product product = Product.of(seller.getId(), "노트북 거치대", null);
        var variant = product.addVariant(10000, List.of());

        product.deleteVariant(variant);
        productRepository.saveAndFlush(product);
        Inventory inventory = inventoryRepository.saveAndFlush(Inventory.of(variant.getId(), 5));


        // when & then
        mockMvc.perform(post("/variants/{variantId}/restore", variant.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d}".formatted(seller.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.variantId").value(variant.getId()));
        assertEquals(VariantStatus.ACTIVE, productRepository.findById(product.getId())
                .orElseThrow().getVariants().getFirst().getStatus());
        assertEquals(InventoryStatus.CLOSED, inventoryRepository.findById(inventory.getId())
                .orElseThrow().getStatus());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"0,400", "1,404", "2,409", "3,409", "4,400", "5,409"})
    @DisplayName("복구 HTTP 요청은 입력·미존재·권한·소유권·미삭제 대상를 검증한다")
    void rejectsInvalidDeletion(int scenario, int expectedStatus) throws Exception {
        // given
        var seller = userRepository.saveAndFlush(User.of("판매자", "error-seller@example.com", PASSWORD_HASH, UserRole.SELLER));
        var other = userRepository.saveAndFlush(User.of("다른판매자", "other-seller@example.com", PASSWORD_HASH, UserRole.SELLER));
        var product = Product.of(seller.getId(), "삭제상품", null);
        var variant = product.addVariant(100, List.of());
        if (scenario != 4) product.deleteVariant(variant);
        if (scenario == 5) product.delete();
        productRepository.saveAndFlush(product);
        if (scenario == 2) { seller.withdraw(); userRepository.saveAndFlush(seller); }
        long sellerId = scenario == 0 ? 0 : scenario == 3 ? other.getId() : seller.getId();
        long targetId = scenario == 1 ? 999999 : variant.getId();
        // when & then
        mockMvc.perform(post("/variants/{id}/restore", targetId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sellerId\":%d}".formatted(sellerId)))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.message").value(scenario == 0
                        ? org.hamcrest.Matchers.startsWith("sellerId ")
                        : org.hamcrest.Matchers.equalTo(switch (scenario) {
                    case 0 -> "sellerId 0보다 커야 합니다";
                    case 1 -> com.ecommerce.project.product.internal.exception.ProductErrorCode.VARIANT_NOT_FOUND.getMessage();
                    case 2 -> com.ecommerce.project.product.internal.exception.ProductErrorCode.SELLER_NOT_AUTHORIZED.getMessage();
                    case 3 -> com.ecommerce.project.product.internal.exception.ProductErrorCode.PRODUCT_OWNER_MISMATCH.getMessage();
                    case 5 -> com.ecommerce.project.product.internal.exception.ProductErrorCode.PRODUCT_DELETED.getMessage();
                    default -> com.ecommerce.project.product.internal.exception.ProductErrorCode.INVALID_VARIANT_STATUS_CHANGE_REQUEST.getMessage();
                })));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(longs = {0L, -1L})
    @DisplayName("복구 대상 ID는 양수여야 하며 기존 HTTP 오류 계약을 유지한다")
    void rejectsNonPositiveTargetId(long targetId) throws Exception {
        // given
        String request = "{\"sellerId\":1}";
        // when & then
        mockMvc.perform(post("/variants/{id}/restore", targetId)
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        com.ecommerce.project.product.internal.exception.ProductErrorCode
                                .INVALID_VARIANT_STATUS_CHANGE_REQUEST.getMessage()));
    }
}
