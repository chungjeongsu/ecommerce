package com.ecommerce.project.order;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.order.api.GetPayableOrderApi;
import com.ecommerce.project.order.api.request.GetPayableOrderReq;
import com.ecommerce.project.order.internal.application.command.CancelOrderCommand;
import com.ecommerce.project.order.internal.application.usecase.CancelOrderUseCase;
import com.ecommerce.project.payment.internal.domain.Payment;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.persist.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.ecommerce.project.order.api.PrepareOrderPaymentResultApi;
import com.ecommerce.project.order.api.request.PrepareOrderPaymentResultReq;
import com.ecommerce.project.order.api.response.PrepareOrderPaymentResultRes;
@MySqlSpringBootTest
@AutoConfigureMockMvc
class PrepareOrderPaymentResultApiIntegrationTest {
    @Autowired PrepareOrderPaymentResultApi api;
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired InventoryRepository inventories;
    @Autowired PaymentRepository payments;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;
    @MockitoBean Clock clock;

    @BeforeEach void setClock() {
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        when(clock.instant()).thenReturn(Instant.parse("2026-01-01T00:00:00Z"));
    }
    @Test @DisplayName("호출자 트랜잭션이 없으면 거절한다")
    void mandatory() {
        // given
        var request = new PrepareOrderPaymentResultReq(1L);
        // when & then
        assertThrows(IllegalTransactionStateException.class, () -> api.execute(request));
    }
    @Test @DisplayName("모든 상태와 지난 기한을 조회해도 저장 데이터는 바뀌지 않는다")
    void allStates() throws Exception {
        // given
        var fixture = order();
        tx().executeWithoutResult(s -> payments.saveAndFlush(Payment.of(fixture.id(), 20000, UUID.randomUUID().toString(), UUID.randomUUID().toString(), LocalDateTime.of(2026,1,1,0,0), fixture.expires())));
        jdbc.update("update orders set created_at=?, expires_at=? where order_id=?", LocalDateTime.of(2019,1,1,0,0), LocalDateTime.of(2020,1,1,0,0), fixture.id());
        for (var state : PrepareOrderPaymentResultRes.Status.values()) {
            jdbc.update("update orders set order_status=? where order_id=?", state.name(), fixture.id());
            var beforeOrder = jdbc.queryForList("select * from orders where order_id=?", fixture.id());
            var beforePayment = jdbc.queryForList("select * from payment where order_id=?", fixture.id());
            var beforeReservation = jdbc.queryForList("select * from inventory_reservation where order_id=?", fixture.id());
            // when
            var result = tx().execute(s -> api.execute(new PrepareOrderPaymentResultReq(fixture.id())));
            // then
            assertEquals(state, result.status());
            assertEquals(fixture.id(), result.orderId());
            assertEquals(20000, result.totalAmount());
            org.assertj.core.api.Assertions.assertThat(jdbc.queryForList("select * from orders where order_id=?", fixture.id())).usingRecursiveComparison().isEqualTo(beforeOrder);
            org.assertj.core.api.Assertions.assertThat(jdbc.queryForList("select * from payment where order_id=?", fixture.id())).usingRecursiveComparison().isEqualTo(beforePayment);
            org.assertj.core.api.Assertions.assertThat(jdbc.queryForList("select * from inventory_reservation where order_id=?", fixture.id())).usingRecursiveComparison().isEqualTo(beforeReservation);
        }
    }
    @Test @DisplayName("없는 주문은 업무 예외를 반환한다")
    void missing() {
        // given
        var request = new PrepareOrderPaymentResultReq(Long.MAX_VALUE);
        // when & then
        assertThrows(BusinessException.class, () -> tx().execute(s -> api.execute(request)));
    }
    @Test @DisplayName("조회 잠금은 호출자 커밋까지 후행 주문 변경을 차단한다")
    void lockHeldUntilCommit() throws Exception {
        // given
        var fixture = order();
        var executor = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(1);
        var commit = new CountDownLatch(1);
        try {
            Future<?> first = executor.submit(() -> tx().executeWithoutResult(s -> {
                api.execute(new PrepareOrderPaymentResultReq(fixture.id()));
                ready.countDown();
                await(commit);
            }));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            // when
            Future<?> second = executor.submit(() -> tx().executeWithoutResult(s -> {
                api.execute(new PrepareOrderPaymentResultReq(fixture.id()));
                jdbc.update("update orders set order_status='CANCELLED' where order_id=?", fixture.id());
            }));
            awaitBlocked(second);
            assertFalse(second.isDone());
            commit.countDown();
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
            // then
            assertEquals("CANCELLED", jdbc.queryForObject("select order_status from orders where order_id=?", String.class, fixture.id()));
        } finally {
            commit.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
    }
    private void awaitBlocked(Future<?> future) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            assertFalse(future.isDone(), "후행 호출이 잠금 대기 전에 종료됨");
            Integer count = jdbc.queryForObject("select count(*) from information_schema.processlist where id <> connection_id() and lower(info) like '%for update%' and lower(info) like '%orders%'", Integer.class);
            if (count != null && count > 0) return;
            Thread.yield();
        }
        fail("주문 FOR UPDATE 대기를 관측하지 못함");
    }

    private void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) throw new AssertionError("커밋 대기 시간 초과");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }

    private TransactionTemplate tx() { return new TransactionTemplate(transactionManager); }

    private long user(UserRole role, boolean withdrawn) {
        return tx().execute(s -> {
            User user = User.of("구매자", UUID.randomUUID() + "@example.com", "$2a$10$" + "a".repeat(53), role);
            if (withdrawn) user.withdraw();
            return users.saveAndFlush(user).getId();
        });
    }

    private Fixture order() throws Exception {
        long buyer = user(UserRole.BUYER, false);
        long variant = tx().execute(s -> {
            Product product = Product.of(1L, "테스트상품", null);
            var item = product.addVariant(10000, List.of());

            products.saveAndFlush(product);
            var preparedInventory = Inventory.of(item.getId(), 10);
            preparedInventory.resume();
            inventories.saveAndFlush(preparedInventory);
            return item.getId();
        });
        String response = mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON)
                .content(("{\"buyerId\":%d,\"items\":[{\"variantId\":%d,\"expectedUnitPrice\":10000,\"quantity\":2}]}").formatted(buyer, variant)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID code = UUID.fromString(JsonPath.read(response, "$.orderCode"));
        var row = jdbc.queryForMap("select order_id, expires_at from orders where buyer_id=?", buyer);
        return new Fixture(buyer, ((Number) row.get("order_id")).longValue(), code, (LocalDateTime) row.get("expires_at"));
    }

    private record Fixture(long buyer, long id, UUID code, LocalDateTime expires) {}
}
