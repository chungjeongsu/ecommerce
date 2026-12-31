package com.ecommerce.project.inventory;

import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.inventory.internal.exception.InventoryErrorCode;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@MySqlSpringBootTest
@AutoConfigureMockMvc
class InventoryManualControlApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired InventoryRepository inventories;
    @Autowired PlatformTransactionManager manager;

    @ParameterizedTest
    @CsvSource({"ACTIVE,0,SELLER_NOT_AUTHORIZED", "CLOSING,0,SELLER_NOT_AUTHORIZED",
            "ACTIVE,1,VARIANT_OWNER_MISMATCH", "CLOSING,1,VARIANT_OWNER_MISMATCH",
            "ACTIVE,2,INVENTORY_NOT_FOUND", "CLOSING,2,INVENTORY_NOT_FOUND",
            "ACTIVE,3,INVENTORY_NOT_CLOSED", "ACTIVE,4,INVENTORY_NOT_CLOSED",
            "CLOSING,4,INVENTORY_NOT_ACTIVE", "CLOSING,5,INVENTORY_NOT_ACTIVE",
            "ACTIVE,6,VARIANT_NOT_ACTIVE", "ACTIVE,7,VARIANT_NOT_ACTIVE"})
    @DisplayName("수동 중지·재개의 권한·소유권·재고 없음·상태·삭제 오류 계약을 유지한다")
    void rejectsInvalidManualRequests(String target, int scenario, InventoryErrorCode expected) throws Exception {
        // given
        long[] ids = new TransactionTemplate(manager).execute(s -> {
            var seller = users.saveAndFlush(User.of("seller", UUID.randomUUID()+"@example.com",
                    "$2a$10$"+"a".repeat(53), UserRole.SELLER));
            var requester = users.saveAndFlush(User.of("other", UUID.randomUUID()+"@example.com",
                    "$2a$10$"+"a".repeat(53), scenario == 0 ? UserRole.BUYER : UserRole.SELLER));
            var product = Product.of(seller.getId(), "Item", null);
            var variant = product.addVariant(100, List.of());
            products.saveAndFlush(product);
            if (scenario != 2) inventories.saveAndFlush(Inventory.of(variant.getId(), 10,
                    scenario == 3 ? InventoryStatus.ACTIVE : scenario == 4 ? InventoryStatus.CLOSING : InventoryStatus.CLOSED));
            if (scenario == 6) product.delete();
            if (scenario == 7) product.deleteVariant(variant);
            products.flush();
            return new long[]{scenario < 2 ? requester.getId() : seller.getId(), variant.getId()};
        });
        // when & then
        mvc.perform(patch("/variants/{variantId}/inventory/{action}", ids[1], "ACTIVE".equals(target) ? "resume" : "close")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sellerId\":%d}".formatted(ids[0])))
                .andExpect(status().is(expected.getStatus().value()))
                .andExpect(jsonPath("$.message").value(expected.getMessage()));
    }
}
