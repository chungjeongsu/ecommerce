package com.ecommerce.project.product;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.*;
import com.ecommerce.project.user.internal.persist.UserRepository;
import java.util.List;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@MySqlSpringBootTest
@AutoConfigureMockMvc
class RestoreSalesFlowIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired InventoryRepository inventories;
    @Autowired PlatformTransactionManager transactions;
    @Autowired JdbcTemplate jdbc;

    @Test
    @DisplayName("삭제·복구 후 재고 수동 재개를 거쳐 주문하며 기존 주문 스냅샷과 예약을 보존한다")
    void requiresManualResumptionAndPreservesHistory() throws Exception {
        // given
        var ids = new TransactionTemplate(transactions).execute(tx -> {
            var seller = users.saveAndFlush(User.of("판매자", "restore-seller@example.com", "$2a$10$" + "a".repeat(53), UserRole.SELLER));
            var buyer = users.saveAndFlush(User.of("구매자", "restore-buyer@example.com", "$2a$10$" + "a".repeat(53), UserRole.BUYER));
            var product = Product.of(seller.getId(), "복구상품", null);
            var variant = product.addVariant(100, List.of());
            products.saveAndFlush(product);
            var inventory = Inventory.of(variant.getId(), 5);
            inventory.resume();
            inventories.saveAndFlush(inventory);
            return new Long[]{seller.getId(), buyer.getId(), product.getId(), variant.getId()};
        });
        String seller = "{\"sellerId\":%d}".formatted(ids[0]);
        String order = "{\"buyerId\":%d,\"items\":[{\"variantId\":%d,\"expectedUnitPrice\":100,\"quantity\":1}]}".formatted(ids[1], ids[3]);
        String created = mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(order)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        var snapshot = jdbc.queryForList("select product_name,unit_price from order_item");
        var reservations = jdbc.queryForList("select * from inventory_reservation");
        // when & then
        mvc.perform(delete("/variants/{id}", ids[3]).contentType(MediaType.APPLICATION_JSON).content(seller)).andExpect(status().isOk());
        mvc.perform(post("/products/{id}/variants", ids[2]).contentType(MediaType.APPLICATION_JSON)
                .content("{\"sellerId\":%d,\"price\":200,\"optionValueIds\":[]}".formatted(ids[0])))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("동일한 옵션값 조합의 Variant가 이미 있습니다."));
        mvc.perform(delete("/products/{id}", ids[2]).contentType(MediaType.APPLICATION_JSON).content(seller)).andExpect(status().isOk());
        mvc.perform(post("/products").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sellerId\":%d,\"name\":\"복구상품\"}".formatted(ids[0])))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("같은 판매자는 동일한 상품명을 사용할 수 없습니다."));
        mvc.perform(post("/variants/{id}/restore", ids[3]).contentType(MediaType.APPLICATION_JSON).content(seller)).andExpect(status().isConflict());
        mvc.perform(post("/products/{id}/restore", ids[2]).contentType(MediaType.APPLICATION_JSON).content(seller)).andExpect(status().isOk());
        mvc.perform(post("/variants/{id}/restore", ids[3]).contentType(MediaType.APPLICATION_JSON).content(seller)).andExpect(status().isOk());
        assertEquals(snapshot, jdbc.queryForList("select product_name,unit_price from order_item"));
        assertEquals(reservations, jdbc.queryForList("select * from inventory_reservation"));
        mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(order)).andExpect(status().isConflict());
        // 예약을 취소하여 마감을 완료한 후 판매자가 재개한다.
        String orderId = com.jayway.jsonpath.JsonPath.read(created, "$.orderCode");
        mvc.perform(post("/orders/{id}/cancel", orderId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"buyerId\":%d}".formatted(ids[1]))).andExpect(status().isOk());
        assertEquals("CLOSED", jdbc.queryForObject("select inventory_status from inventory", String.class));
        mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(order)).andExpect(status().isConflict());
        mvc.perform(patch("/variants/{id}/inventory/status", ids[3]).contentType(MediaType.APPLICATION_JSON)
                .content("{\"sellerId\":%d,\"status\":\"ACTIVE\"}".formatted(ids[0]))).andExpect(status().isOk());
        mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(order)).andExpect(status().isCreated());
    }
}
