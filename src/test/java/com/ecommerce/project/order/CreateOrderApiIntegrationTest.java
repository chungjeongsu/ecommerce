package com.ecommerce.project.order;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.ecommerce.project.inventory.api.ReserveInventoryApi;
import com.ecommerce.project.inventory.api.response.ReserveInventoryRes;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.persist.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@MySqlSpringBootTest
@AutoConfigureMockMvc
class CreateOrderApiIntegrationTest {
    @MockitoSpyBean ReserveInventoryApi reserveInventory;
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired InventoryRepository inventories;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired Clock clock;

    @Test
    @DisplayName("가격이 일치해도 판매 중지 재고는 부족 목록과 구분된 409로 거절한다")
    void rejectsClosedInventory() throws Exception {
        // given
        long buyer = buyer();
        long id = variant("중지상품", 5);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            inventories.findByVariantIdForUpdate(id).orElseThrow().startClosingAndCloseIfFinished();
        });
        var before = counts();
        // when & then
        mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(
                "{\"buyerId\":" + buyer + ",\"items\":[{\"variantId\":" + id + ",\"quantity\":1,\"expectedUnitPrice\":10000}]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.shortages").doesNotExist());
        assertEquals(before, counts());
    }

    @Test
    @DisplayName("단가 누락과 음수는 400이며 두 번째 가격 불일치는 주문과 예약 없이 409다")
    void rejectsInvalidAndChangedPrices() throws Exception {
        // given
        long buyer = buyer();
        long first = variant("첫상품", 5);
        long second = variant("둘상품", 5);
        var before = counts();
        // when & then
        for (String price : List.of("", ",\"expectedUnitPrice\":-1")) {
            mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(
                    "{\"buyerId\":" + buyer + ",\"items\":[{\"variantId\":" + first + ",\"quantity\":1" + price + "}]}"))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(
                "{\"buyerId\":" + buyer + ",\"items\":[{\"variantId\":" + first + ",\"quantity\":1,\"expectedUnitPrice\":10000},{\"variantId\":" + second + ",\"quantity\":1,\"expectedUnitPrice\":9999}]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("상품 가격이 변경되었습니다."))
                .andExpect(jsonPath("$.shortages").doesNotExist());
        assertEquals(before, counts());
        verify(reserveInventory, never()).execute(any());
    }

    @Test
    @DisplayName("0원 가격이 일치하면 서버 스냅샷과 예약을 생성한다")
    void acceptsZeroPrice() throws Exception {
        // given
        long buyer = buyer();
        long id = variant("무료상품", 5);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            var product = products.findByVariantIdForChange(id).orElseThrow();
            product.changeVariantPrice(product.getVariants().getFirst(), 0);
        });
        // when
        order(buyer, "{\"variantId\":" + id + ",\"quantity\":1,\"expectedUnitPrice\":0}");
        // then
        assertEquals(0, jdbc.queryForObject("select unit_price from order_item where variant_id=?", Integer.class, id));
        assertEquals(1, jdbc.queryForObject("select count(*) from inventory_reservation", Integer.class));
    }

    @Test
    @DisplayName("같은 상품을 반복 주문해도 각 주문은 생성 당시의 상품 정보를 보존한다")
    void repeatOrdersPreserveSnapshots() throws Exception {
        // given
        long buyer = buyer();
        long variant = variant("기존상품", 10);
        LocalDateTime before = LocalDateTime.now(clock).minusSeconds(1);
        // when
        String first = order(buyer, "{\"variantId\":" + variant + ",\"expectedUnitPrice\":10000,\"quantity\":2}");
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Product product = products.findAll().stream().filter(p -> p.getVariants().stream().anyMatch(v -> v.getId().equals(variant))).findFirst().orElseThrow();
            product.changeName("변경상품");
            product.changeVariantPrice(product.getVariants().get(0), 15000);
        });
        String second = order(buyer, "{\"variantId\":" + variant + ",\"expectedUnitPrice\":15000,\"quantity\":3}");
        LocalDateTime after = LocalDateTime.now(clock).plusSeconds(1);
        // then
        assertNotEquals(first, second);
        var rows = jdbc.queryForList("select o.order_status, o.created_at, o.expires_at, i.product_name, i.unit_price, i.quantity, r.inventory_reservation_status, r.quantity as reserved from orders o join order_item i on i.order_id=o.order_id join inventory_reservation r on r.order_item_id=i.order_item_id and r.order_id=o.order_id where o.buyer_id=? order by o.order_id", buyer);
        assertEquals(2, rows.size());
        for (int index = 0; index < 2; index++) {
            var row = rows.get(index);
            assertEquals("ACCEPTED", row.get("order_status"));
            assertEquals(index == 0 ? "기존상품" : "변경상품", row.get("product_name"));
            long price = ((Number) row.get("unit_price")).longValue();
            int quantity = ((Number) row.get("quantity")).intValue();
            assertEquals(index == 0 ? 10000 : 15000, price);
            assertEquals(index == 0 ? 2 : 3, quantity);
            assertEquals(index == 0 ? 20000 : 45000, price * quantity);
            assertEquals("RESERVED", row.get("inventory_reservation_status"));
            assertEquals(quantity, ((Number) row.get("reserved")).intValue());
            LocalDateTime created = (LocalDateTime) row.get("created_at");
            LocalDateTime expires = (LocalDateTime) row.get("expires_at");
            assertFalse(created.isBefore(before));
            assertFalse(created.isAfter(after));
            assertEquals(created.plusMinutes(30), expires);
        }
    }

    @Test
    @DisplayName("실제 재고가 부족하면 모든 부족 항목을 반환하고 주문과 예약을 롤백한다")
    void shortagesRollback() throws Exception {
        // given
        long buyer = buyer();
        long first = variant("부족상품일", 1);
        long second = variant("부족상품이", 2);
        List<Integer> before = counts();
        // when & then
        mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(("{\"buyerId\":%d,\"items\":[{\"variantId\":%d,\"expectedUnitPrice\":10000,\"quantity\":3},{\"variantId\":%d,\"expectedUnitPrice\":10000,\"quantity\":4}]}").formatted(buyer, first, second)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.shortages.length()").value(2))
                .andExpect(jsonPath("$.shortages[?(@.variantId == %d)].availableQuantity", first).value(org.hamcrest.Matchers.contains(1)))
                .andExpect(jsonPath("$.shortages[?(@.variantId == %d)].availableQuantity", second).value(org.hamcrest.Matchers.contains(2)))
                .andExpect(jsonPath("$..orderId").doesNotExist())
                .andExpect(jsonPath("$..orderItemId").doesNotExist());
        assertEquals(before, counts());
    }

    @Test
    @DisplayName("HTTP 예약 후 예외가 발생하면 일반 오류 응답과 함께 모든 변경이 롤백된다")
    void httpReservationExceptionRollsBack() throws Exception {
        // given
        long buyer = buyer();
        long id = variant("예외상품", 5);
        var before = counts();
        ReserveInventoryApi target = AopTestUtils.getUltimateTargetObject(reserveInventory);
        doAnswer(invocation -> {
            var result = (ReserveInventoryRes) invocation.callRealMethod();
            assertTrue(result.reserved());
            throw new IllegalStateException("controlled reservation failure");
        }).when(target).execute(any());
        try {
            // when & then
            mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON)
                    .content(("{\"buyerId\":%d,\"items\":[{\"variantId\":%d,\"expectedUnitPrice\":10000,\"quantity\":2}]}").formatted(buyer, id)))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.message").value("예상하지 못한 서버 오류가 발생했습니다."));
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                assertEquals(before, counts());
                Inventory inventory = inventories.findByVariantId(id).orElseThrow();
                assertEquals(5, inventory.getAvailableQuantity());
                assertEquals(0, inventory.getReservedQuantity());
                assertTrue(inventory.getReservations().isEmpty());
            });
        } finally {
            reset(target);
        }
    }

    @Test
    @DisplayName("동시 HTTP 주문은 마지막 재고를 한 주문에만 예약한다")
    void concurrentHttpOrdersReserveLastStockOnce() throws Exception {
        // given
        long buyer = buyer();
        long id = variant("경합상품", 1);
        var before = counts();
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        ReserveInventoryApi target = AopTestUtils.getUltimateTargetObject(reserveInventory);

        var executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> request = () -> {
                ready.countDown();
                assertTrue(start.await(30, TimeUnit.SECONDS));
                return mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON)
                        .content(("{\"buyerId\":%d,\"items\":[{\"variantId\":%d,\"expectedUnitPrice\":10000,\"quantity\":1}]}").formatted(buyer, id)))
                        .andReturn().getResponse().getStatus();
            };
            var first = executor.submit(request);
            var second = executor.submit(request);
            // when
            assertTrue(ready.await(30, TimeUnit.SECONDS));
            start.countDown();
            var results = List.of(first.get(), second.get());
            // then
            assertEquals(1, results.stream().filter(code -> code == 201).count());
            assertEquals(1, results.stream().filter(code -> code == 409).count());
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                var after = counts();
                for (int i = 0; i < 2; i++) assertEquals(before.get(i) + 1, after.get(i));
                Inventory inventory = inventories.findByVariantId(id).orElseThrow();
                assertEquals(1, inventory.getReservedQuantity());
                assertEquals(0, inventory.getAvailableQuantity());
                assertEquals(1, jdbc.queryForObject("select count(*) from orders o join order_item i on i.order_id=o.order_id join inventory_reservation r on r.order_id=o.order_id and r.order_item_id=i.order_item_id where o.buyer_id=? and i.variant_id=? and i.quantity=1 and r.quantity=1 and r.inventory_reservation_status='RESERVED'", Integer.class, buyer, id));
            });
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(30, TimeUnit.SECONDS));
            reset(target);
        }
    }

    private String order(long buyer, String item) throws Exception {
        String response = mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content("{\"buyerId\":" + buyer + ",\"items\":[" + item + "]}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.orderCode").isNotEmpty())
                .andExpect(jsonPath("$.*", org.hamcrest.Matchers.hasSize(1)))
                .andExpect(jsonPath("$..orderId").doesNotExist()).andExpect(jsonPath("$..orderItemId").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.orderCode");
    }

    private List<Integer> counts() {
        return List.of(jdbc.queryForObject("select count(*) from orders", Integer.class), jdbc.queryForObject("select count(*) from order_item", Integer.class), jdbc.queryForObject("select count(*) from inventory_reservation", Integer.class));
    }

    private long buyer() {
        return new TransactionTemplate(transactionManager).execute(status -> users.saveAndFlush(User.of("구매자", UUID.randomUUID() + "@example.com", "$2a$10$" + "a".repeat(53), UserRole.BUYER)).getId());
    }

    private long variant(String name, int quantity) {
        return new TransactionTemplate(transactionManager).execute(status -> {
            Product product = Product.of(1L, name, null);
            var variant = product.addVariant(10000, List.of());

            products.saveAndFlush(product);
            var preparedInventory = Inventory.of(variant.getId(), quantity);
            preparedInventory.resume();
            inventories.saveAndFlush(preparedInventory);
            return variant.getId();
        });
    }
}
