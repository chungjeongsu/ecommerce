package com.ecommerce.project.inventory;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.persist.UserRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@MySqlSpringBootTest
@AutoConfigureMockMvc
class CloseInventoryApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired InventoryRepository inventories;
    @Autowired PlatformTransactionManager transactions;

    @Test @DisplayName("예약 유무와 판매자 권한에 따라 마감 상태를 반환한다")
    void closes_inventory() throws Exception {
        // given
        Long[] ids = new TransactionTemplate(transactions).execute(status -> {
            var seller = users.saveAndFlush(User.of("seller", UUID.randomUUID() + "@example.com", "$2a$10$" + "a".repeat(53), UserRole.SELLER));
            var other = users.saveAndFlush(User.of("other", UUID.randomUUID() + "@example.com", "$2a$10$" + "a".repeat(53), UserRole.SELLER));
            var product = Product.of(seller.getId(), "Item", null);
            var first = product.addVariant(10000, List.of());
            products.saveAndFlush(product);
            var secondProduct = Product.of(seller.getId(), "Other item", null);
            var second = secondProduct.addVariant(20000, List.of());
            products.saveAndFlush(secondProduct);
            var preparedInventory = Inventory.of(first.getId(), 10); preparedInventory.resume(); inventories.saveAndFlush(preparedInventory);
            var reserved = Inventory.of(second.getId(), 10);
            reserved.resume();
            reserved.reserve(101L, 201L, 2);
            inventories.saveAndFlush(reserved);
            return new Long[]{seller.getId(), other.getId(), first.getId(), second.getId()};
        });
        // when & then
        mvc.perform(patch("/variants/{variantId}/inventory/status", ids[2]).contentType(MediaType.APPLICATION_JSON)
                .content("{\"sellerId\":%d,\"status\":\"CLOSING\"}".formatted(ids[1]))).andExpect(status().isForbidden());
        mvc.perform(patch("/variants/{variantId}/inventory/status", ids[2]).contentType(MediaType.APPLICATION_JSON)
                .content("{\"sellerId\":%d,\"status\":\"CLOSING\"}".formatted(ids[0]))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOSED"));
        mvc.perform(patch("/variants/{variantId}/inventory/status", ids[3]).contentType(MediaType.APPLICATION_JSON)
                .content("{\"sellerId\":%d,\"status\":\"CLOSING\"}".formatted(ids[0]))).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOSING"));
        mvc.perform(patch("/variants/{variantId}/inventory/status", ids[3]).contentType(MediaType.APPLICATION_JSON)
                .content("{\"sellerId\":%d,\"status\":\"ACTIVE\"}".formatted(ids[0]))).andExpect(status().isConflict());
    }
}
