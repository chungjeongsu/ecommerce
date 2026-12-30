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

@MySqlSpringBootTest
@AutoConfigureMockMvc
class GetPayableOrderApiIntegrationTest {
    @Autowired GetPayableOrderApi api;
    @Autowired MockMvc mvc;
    @Autowired CancelOrderUseCase cancel;
    @Autowired PaymentRepository payments;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired InventoryRepository inventories;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;
    @MockitoBean Clock clock;

    @BeforeEach
    void setClock() {
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        when(clock.instant()).thenReturn(Instant.parse("2026-01-01T00:00:00Z"));
    }

    @Test
    @DisplayName("호출자 트랜잭션이 없으면 결제 대상 조회를 거절한다")
    void rejectsCallsWithoutTransaction() {
        // given
        var request = new GetPayableOrderReq(1L, UUID.randomUUID());
        // when & then
        assertThrows(IllegalTransactionStateException.class, () -> api.execute(request));
    }

    @Test
    @DisplayName("기한 내 본인 주문의 결제 정보와 예약 완료 여부를 반환한다")
    void returnsPayableOrder() throws Exception {
        // given
        var fixture = order();
        // when
        var result = tx().execute(s -> api.execute(new GetPayableOrderReq(fixture.buyer(), fixture.code())));
        // then
        assertEquals(fixture.id(), result.orderId());
        assertEquals(fixture.code(), result.orderCode());
        assertEquals(20000, result.totalAmount());
        assertEquals(fixture.expires(), result.expiresAt());
        assertTrue(result.reservationCompleted());
        assertEquals(1, jdbc.queryForObject("select count(*) from inventory_reservation where order_id=? and inventory_reservation_status='RESERVED' and quantity=2", Integer.class, fixture.id()));
    }

    @Test
    @DisplayName("판매자와 탈퇴 구매자 및 다른 구매자의 접근을 거절한다")
    void rejectsUnauthorizedAndOtherBuyer() throws Exception {
        // given
        var fixture = order();
        long seller = user(UserRole.SELLER, false);
        long withdrawn = user(UserRole.BUYER, true);
        long other = user(UserRole.BUYER, false);
        // when & then
        for (long buyer : List.of(seller, withdrawn, other)) assertStatus(HttpStatus.FORBIDDEN, buyer, fixture.code());
    }

    @Test
    @DisplayName("존재하지 않는 주문은 찾을 수 없다")
    void rejectsMissingOrder() {
        // given
        long buyer = user(UserRole.BUYER, false);
        // when & then
        assertStatus(HttpStatus.NOT_FOUND, buyer, UUID.randomUUID());
    }

    @Test
    @DisplayName("종료된 주문은 결제할 수 없다")
    void rejectsTerminalOrders() throws Exception {
        // given
        var fixture = order();
        for (String state : List.of("CANCELLED", "EXPIRED")) {
            jdbc.update("update orders set order_status=? where order_id=?", state, fixture.id());
            // when & then
            assertStatus(HttpStatus.CONFLICT, fixture.buyer(), fixture.code());
        }
    }

    @Test
    @DisplayName("만료 직전에는 허용하고 만료 정각부터 거절한다")
    void expirationBoundary() throws Exception {
        // given
        var fixture = order();
        Instant expiry = fixture.expires().toInstant(ZoneOffset.UTC);
        when(clock.instant()).thenReturn(expiry.minusNanos(1000));
        // when & then
        assertNotNull(tx().execute(s -> api.execute(new GetPayableOrderReq(fixture.buyer(), fixture.code()))));
        when(clock.instant()).thenReturn(expiry);
        assertStatus(HttpStatus.CONFLICT, fixture.buyer(), fixture.code());
        when(clock.instant()).thenReturn(expiry.plusSeconds(1));
        assertStatus(HttpStatus.CONFLICT, fixture.buyer(), fixture.code());
    }

    @Test
    @DisplayName("승인 시작 트랜잭션이 먼저 잠그면 취소는 커밋 후 거절된다")
    void approvalBeforeCancellation() throws Exception {
        // given
        var fixture = order();
        var executor = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(1);
        var commit = new CountDownLatch(1);
        try {
            Future<?> first = executor.submit(() -> tx().executeWithoutResult(s -> {
                var result = api.execute(new GetPayableOrderReq(fixture.buyer(), fixture.code()));
                var payment = Payment.of(result.orderId(), result.totalAmount(), UUID.randomUUID().toString(),
                        UUID.randomUUID().toString(), LocalDateTime.now(clock), result.expiresAt());
                payment.startApproval(UUID.randomUUID().toString());
                payments.saveAndFlush(payment);
                ready.countDown();
                await(commit);
            }));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            // when
            Future<?> second = executor.submit(() -> cancel.execute(new CancelOrderCommand(fixture.buyer(), fixture.code())));
            awaitBlocked(second);
            assertFalse(first.isDone());
            commit.countDown();
            first.get(10, TimeUnit.SECONDS);
            assertConflict(second);
            // then
            assertState(fixture, "ACCEPTED", "RESERVED", "IN_PROGRESS", 1);
        } finally {
            commit.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    @Test
    @DisplayName("취소 트랜잭션이 먼저 잠그면 승인 시작은 커밋 후 거절된다")
    void cancellationBeforeApproval() throws Exception {
        // given
        var fixture = order();
        var executor = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(1);
        var commit = new CountDownLatch(1);
        try {
            Future<?> first = executor.submit(() -> tx().executeWithoutResult(s -> {
                cancel.execute(new CancelOrderCommand(fixture.buyer(), fixture.code()));
                ready.countDown();
                await(commit);
            }));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            // when
            Future<?> second = executor.submit(() -> tx().executeWithoutResult(s -> {
                var result = api.execute(new GetPayableOrderReq(fixture.buyer(), fixture.code()));
                var payment = Payment.of(result.orderId(), result.totalAmount(), UUID.randomUUID().toString(),
                        UUID.randomUUID().toString(), LocalDateTime.now(clock), result.expiresAt());
                payment.startApproval(UUID.randomUUID().toString());
                payments.saveAndFlush(payment);
            }));
            awaitBlocked(second);
            assertFalse(first.isDone());
            commit.countDown();
            first.get(10, TimeUnit.SECONDS);
            assertConflict(second);
            // then
            assertState(fixture, "CANCELLED", "RELEASED", null, 0);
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

    private void assertConflict(Future<?> future) throws Exception {
        ExecutionException ex = assertThrows(ExecutionException.class, () -> future.get(10, TimeUnit.SECONDS));
        assertInstanceOf(BusinessException.class, ex.getCause());
        assertEquals(HttpStatus.CONFLICT, ((BusinessException) ex.getCause()).getErrorCode().getStatus());
    }

    private void assertState(Fixture fixture, String order, String reservation, String payment, int count) {
        assertEquals(order, jdbc.queryForObject("select order_status from orders where order_id=?", String.class, fixture.id()));
        assertEquals(reservation, jdbc.queryForObject("select inventory_reservation_status from inventory_reservation where order_id=?", String.class, fixture.id()));
        assertEquals(count, jdbc.queryForObject("select count(*) from payment where order_id=?", Integer.class, fixture.id()));
        if (payment != null) assertEquals(payment, jdbc.queryForObject("select payment_status from payment where order_id=?", String.class, fixture.id()));
    }

    private void assertStatus(HttpStatus expected, long buyer, UUID code) {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> tx().execute(s -> api.execute(new GetPayableOrderReq(buyer, code))));
        assertEquals(expected, ex.getErrorCode().getStatus());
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

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"MISSING", "CONFIRMED", "RELEASED", "QUANTITY"})
    @DisplayName("접수 주문도 실제 예약이 다르면 예약 미완료를 반환한다")
    void actualReservationRequired(String fault) throws Exception {
        // given
        var fixture = order();
        if (fault.equals("MISSING")) jdbc.update("DELETE FROM inventory_reservation WHERE order_id=?", fixture.id());
        else if (fault.equals("QUANTITY")) jdbc.update("UPDATE inventory_reservation SET quantity=1 WHERE order_id=?", fixture.id());
        else jdbc.update("UPDATE inventory_reservation SET inventory_reservation_status=? WHERE order_id=?", fault, fixture.id());
        // when
        var result = tx().execute(s -> api.execute(new GetPayableOrderReq(fixture.buyer(), fixture.code())));
        // then
        assertFalse(result.reservationCompleted());
    }
}
