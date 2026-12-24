package com.ecommerce.project.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.VariantStatus;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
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

    @Autowired
    private InventoryRepository inventoryRepository;

    @Test
    @DisplayName("Variant 중지는 예약이 없는 연결 Inventory를 CLOSED로 마감한다")
    void stops_variant_and_starts_inventory_closing() throws Exception {
        // given
        User seller = saveSeller("variant-inventory-closing@example.com");
        Product product = Product.of(seller.getId(), "Status Item", null);
        var variant = product.addVariant(10000, java.util.List.of());
        product.activateVariant(variant);
        productRepository.saveAndFlush(product);
        Inventory inventory = inventoryRepository.saveAndFlush(Inventory.of(variant.getId(), 5));

        // when & then
        mockMvc.perform(patch("/variants/{variantId}/status", variant.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"status\":\"STOPPED\"}".formatted(seller.getId())))
                .andExpect(status().isOk());
        assertEquals(VariantStatus.STOPPED, productRepository.findById(product.getId())
                .orElseThrow().getVariants().getFirst().getStatus());
        assertEquals(InventoryStatus.CLOSED, inventoryRepository.findById(inventory.getId())
                .orElseThrow().getStatus());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    @DisplayName("판매자 마감 후 Variant를 중지해도 재고 상태와 예약이 유지된다")
    void stops_variant_after_seller_closes_inventory(boolean reserved) throws Exception {
        // given
        User seller = saveSeller("seller-close-" + reserved + "@example.com");
        Product product = Product.of(seller.getId(), "Status Item", null);
        var variant = product.addVariant(10000, java.util.List.of());
        product.activateVariant(variant);
        productRepository.saveAndFlush(product);
        Inventory inventory = Inventory.of(variant.getId(), 5);
        if (reserved) {
            inventory.reserve(101L, 201L, 2);
        }
        inventoryRepository.saveAndFlush(inventory);
        String expectedStatus = reserved ? "CLOSING" : "CLOSED";
        mockMvc.perform(patch("/variants/{variantId}/inventory/status", variant.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"status\":\"CLOSING\"}".formatted(seller.getId())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(expectedStatus));

        // when
        mockMvc.perform(patch("/variants/{variantId}/status", variant.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"status\":\"STOPPED\"}".formatted(seller.getId())))
                .andExpect(status().isOk());

        // then
        assertEquals(VariantStatus.STOPPED, productRepository.findById(product.getId())
                .orElseThrow().getVariants().getFirst().getStatus());
        Inventory found = inventoryRepository.findById(inventory.getId()).orElseThrow();
        assertEquals(InventoryStatus.valueOf(expectedStatus), found.getStatus());
        assertEquals(reserved ? 2 : 0, found.getReservedQuantity());
    }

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
