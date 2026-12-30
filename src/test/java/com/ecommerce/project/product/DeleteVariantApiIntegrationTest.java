package com.ecommerce.project.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
class DeleteVariantApiIntegrationTest {
    private static final String PASSWORD_HASH = "$2a$10$" + "a".repeat(53);
    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private InventoryRepository inventoryRepository;

    @Test
    @DisplayName("삭제 요청은 Inventory를 마감하고 Variant를 DELETED로 보존한다")
    void stops_variant_and_inventory() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(
                User.of("판매자", "delete-variant@example.com", PASSWORD_HASH, UserRole.SELLER));
        Product product = Product.of(seller.getId(), "노트북 거치대", null);
        var variant = product.addVariant(10000, List.of());

        productRepository.saveAndFlush(product);
        Inventory inventory = inventoryRepository.saveAndFlush(Inventory.of(variant.getId(), 5));
        inventory.resume();

        // when & then
        mockMvc.perform(delete("/variants/{variantId}", variant.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d}".formatted(seller.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELETED"))
                .andExpect(jsonPath("$.variantId").value(variant.getId()));
        assertEquals(VariantStatus.DELETED, productRepository.findById(product.getId())
                .orElseThrow().getVariants().getFirst().getStatus());
        assertEquals(InventoryStatus.CLOSED, inventoryRepository.findById(inventory.getId())
                .orElseThrow().getStatus());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"0,400", "1,404", "2,409", "3,409", "4,400"})
    @DisplayName("삭제 HTTP 요청은 입력·미존재·권한·소유권·중복 삭제를 검증한다")
    void rejectsInvalidDeletion(int scenario, int expectedStatus) throws Exception {
        // given
        var seller = userRepository.saveAndFlush(User.of("판매자", "error-seller@example.com", PASSWORD_HASH, UserRole.SELLER));
        var other = userRepository.saveAndFlush(User.of("다른판매자", "other-seller@example.com", PASSWORD_HASH, UserRole.SELLER));
        var product = Product.of(seller.getId(), "삭제상품", null);
        var variant = product.addVariant(100, List.of());
        if (scenario == 4) product.deleteVariant(variant);
        productRepository.saveAndFlush(product);
        if (scenario == 2) { seller.withdraw(); userRepository.saveAndFlush(seller); }
        long sellerId = scenario == 0 ? 0 : scenario == 3 ? other.getId() : seller.getId();
        long targetId = scenario == 1 ? 999999 : variant.getId();
        // when & then
        mockMvc.perform(delete("/variants/{id}", targetId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sellerId\":%d}".formatted(sellerId)))
                .andExpect(status().is(expectedStatus));
    }
}
