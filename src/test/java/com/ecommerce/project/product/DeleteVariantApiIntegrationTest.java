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
    @DisplayName("삭제 요청은 Inventory를 마감하고 Variant를 STOPPED로 보존한다")
    void stops_variant_and_inventory() throws Exception {
        // given
        User seller = userRepository.saveAndFlush(
                User.of("판매자", "delete-variant@example.com", PASSWORD_HASH, UserRole.SELLER));
        Product product = Product.of(seller.getId(), "노트북 거치대", null);
        var variant = product.addVariant(10000, List.of());
        product.activateVariant(variant);
        productRepository.saveAndFlush(product);
        Inventory inventory = inventoryRepository.saveAndFlush(Inventory.of(variant.getId(), 5));

        // when & then
        mockMvc.perform(delete("/variants/{variantId}", variant.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d}".formatted(seller.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("STOPPED"));
        assertEquals(VariantStatus.STOPPED, productRepository.findById(product.getId())
                .orElseThrow().getVariants().getFirst().getStatus());
        assertEquals(InventoryStatus.CLOSING, inventoryRepository.findById(inventory.getId())
                .orElseThrow().getStatus());
    }
}
