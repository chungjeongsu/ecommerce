package com.ecommerce.project.order;

import static org.junit.jupiter.api.Assertions.*;
<<<<<<< HEAD

import com.ecommerce.project.order.api.*;
import com.ecommerce.project.order.api.request.*;
import com.ecommerce.project.order.internal.domain.*;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
=======
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.order.internal.application.command.CancelOrderCommand;
import com.ecommerce.project.order.internal.application.usecase.CancelOrderUseCase;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import org.springframework.http.HttpStatus;
import com.ecommerce.project.inventory.api.ConfirmInventoryReservationApi;
import com.ecommerce.project.inventory.api.ReleaseInventoryReservationApi;
import com.ecommerce.project.inventory.api.request.ConfirmInventoryReservationReq;
import com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.order.api.ApplyOrderPaymentResultApi;
import com.ecommerce.project.order.api.PrepareOrderPaymentResultApi;
import com.ecommerce.project.order.api.request.ApplyOrderPaymentResultReq;
import com.ecommerce.project.order.api.request.ApplyOrderPaymentResultReq.Outcome;
import com.ecommerce.project.order.api.request.PrepareOrderPaymentResultReq;
import com.ecommerce.project.payment.internal.domain.Payment;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.persist.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.IllegalTransactionStateException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
>>>>>>> origin/main
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@MySqlSpringBootTest
<<<<<<< HEAD
class OrderPaymentApiIntegrationTest {
    @Autowired OrderRepository repository;
    @Autowired PlatformTransactionManager manager;
    @Autowired GetPaymentOrderApi get;
    @Autowired MarkOrderPaidApi pay;
    @Autowired CancelOrderByPaymentApi cancel;
    @Autowired ExpireOrderByPaymentApi expire;

    @Test
    @DisplayName("상위 트랜잭션이 실패하면 결제 완료 취소 만료가 각각 롤백된다")
    void transitionsRollbackWithCaller() {
        // given
        var tx = new TransactionTemplate(manager);
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        Long id = tx.execute(s -> repository.save(Order.of(UUID.randomUUID(), 10L, List.of(OrderItem.of(1L, "상품", null, 10000, 1)), now, now.plusMinutes(10))).getId());
        List<Runnable> changes = List.of(() -> pay.execute(new MarkOrderPaidReq(id)), () -> cancel.execute(new CancelOrderByPaymentReq(id)), () -> expire.execute(new ExpireOrderByPaymentReq(id, now.plusMinutes(10))));
        // when & then
        for (Runnable change : changes) {
            assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(s -> { change.run(); throw new IllegalStateException(); }));
            assertEquals(OrderStatus.READY, tx.execute(s -> repository.findById(id).orElseThrow().getStatus()));
        }
    }

    @Test
    @DisplayName("조회가 획득한 주문 잠금은 호출자 트랜잭션 종료까지 다른 변경을 대기시킨다")
    void lockHeldUntilCallerCompletes() throws Exception {
        // given
        var tx = new TransactionTemplate(manager);
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        Long id = tx.execute(s -> repository.save(Order.of(UUID.randomUUID(), 10L, List.of(OrderItem.of(1L, "상품", null, 10000, 1)), now, now.plusMinutes(10))).getId());
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var started = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> tx.executeWithoutResult(s -> {
                get.execute(new GetPaymentOrderReq(id));
                locked.countDown();
                try { if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("timeout"); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
            }));
            assertTrue(locked.await(10, TimeUnit.SECONDS));
            // when
            var second = executor.submit(() -> { started.countDown(); pay.execute(new MarkOrderPaidReq(id)); });
            assertTrue(started.await(10, TimeUnit.SECONDS));
            // then
            assertThrows(TimeoutException.class, () -> second.get(300, TimeUnit.MILLISECONDS));
            release.countDown();
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
            assertEquals(OrderStatus.PAID, tx.execute(s -> repository.findById(id).orElseThrow().getStatus()));
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }
=======
@AutoConfigureMockMvc
class OrderPaymentApiIntegrationTest {
    @Autowired PrepareOrderPaymentResultApi prepareOrderPaymentResultApi;
    @Autowired ApplyOrderPaymentResultApi applyOrderPaymentResultApi;
    @Autowired ConfirmInventoryReservationApi confirmInventoryReservationApi;
    @Autowired ReleaseInventoryReservationApi releaseInventoryReservationApi;
    @Autowired CancelOrderUseCase cancelOrderUseCase;
    @Autowired OrderRepository orders;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired InventoryRepository inventories;
    @Autowired PaymentRepository payments;
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;
    @MockitoBean Clock clock;

    @BeforeEach
    void setClock() {
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        when(clock.instant()).thenReturn(Instant.parse("2026-01-01T00:00:00Z"));
    }

    @ParameterizedTest
    @EnumSource(Outcome.class)
    @DisplayName("확정 결제 결과에 따라 주문과 결제 및 재고 예약이 함께 완료된다")
    void appliesPaymentResult(Outcome outcome) throws Exception {
        // given
        var tx = new TransactionTemplate(transactionManager);
        long buyer = tx.execute(s -> users.saveAndFlush(User.of("구매자", UUID.randomUUID() + "@example.com", "$2a$10$" + "a".repeat(53), UserRole.BUYER)).getId());
        long variant = tx.execute(s -> {
            Product product = Product.of(1L, "테스트상품", null);
            var item = product.addVariant(10000, List.of());
            product.activateVariant(item);
            product.changeStatus(ProductStatus.ON_SALE);
            products.saveAndFlush(product);
            inventories.saveAndFlush(Inventory.of(item.getId(), 10));
            return item.getId();
        });
        mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON)
                .content(("{\"buyerId\":%d,\"items\":[{\"variantId\":%d,\"quantity\":2}]}").formatted(buyer, variant)))
                .andExpect(status().isCreated());
        var row = jdbc.queryForMap("select order_id, expires_at from orders where buyer_id=?", buyer);
        long orderId = ((Number) row.get("order_id")).longValue();
        LocalDateTime deadline = (LocalDateTime) row.get("expires_at");
        long paymentId = tx.execute(s -> {
            Payment payment = Payment.of(orderId, 20000, UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                    LocalDateTime.now(clock), deadline.plusMinutes(1));
            payment.startApproval(UUID.randomUUID().toString());
            return payments.saveAndFlush(payment).getId();
        });

        // when
        tx.executeWithoutResult(s -> {
            prepareOrderPaymentResultApi.execute(new PrepareOrderPaymentResultReq(orderId));
            Payment payment = payments.findById(paymentId).orElseThrow();
            switch (outcome) {
                case PAID -> payment.complete();
                case CANCELLED -> payment.abort();
                case EXPIRED -> payment.expireByPgConfirmation();
            }
            var result = applyOrderPaymentResultApi.execute(new ApplyOrderPaymentResultReq(orderId, outcome, 20000,
                    outcome == Outcome.EXPIRED ? deadline : LocalDateTime.now(clock)));
            assertTrue(result.changed());
            if (result.changed()) {
                if (outcome == Outcome.PAID) confirmInventoryReservationApi.execute(new ConfirmInventoryReservationReq(orderId));
                else releaseInventoryReservationApi.execute(new ReleaseInventoryReservationReq(orderId));
            }
        });

        // 중복 결과는 재고 후속 처리를 다시 호출하지 않는다.
        var beforeOrder = jdbc.queryForMap("select * from orders where order_id=?", orderId);
        var beforePayment = jdbc.queryForMap("select * from payment where payment_id=?", paymentId);
        var beforeReservation = jdbc.queryForList("select * from inventory_reservation where order_id=?", orderId);
        var beforeInventory = jdbc.queryForMap("select * from inventory where variant_id=?", variant);
        tx.executeWithoutResult(s -> {
            prepareOrderPaymentResultApi.execute(new PrepareOrderPaymentResultReq(orderId));
            var repeated = applyOrderPaymentResultApi.execute(new ApplyOrderPaymentResultReq(orderId, outcome, 20000,
                    outcome == Outcome.EXPIRED ? deadline : LocalDateTime.now(clock)));
            assertFalse(repeated.changed());
            if (repeated.changed()) {
                if (outcome == Outcome.PAID) confirmInventoryReservationApi.execute(new ConfirmInventoryReservationReq(orderId));
                else releaseInventoryReservationApi.execute(new ReleaseInventoryReservationReq(orderId));
            }
        });
        assertThat(jdbc.queryForMap("select * from orders where order_id=?", orderId)).usingRecursiveComparison().isEqualTo(beforeOrder);
        assertThat(jdbc.queryForMap("select * from payment where payment_id=?", paymentId)).usingRecursiveComparison().isEqualTo(beforePayment);
        assertThat(jdbc.queryForList("select * from inventory_reservation where order_id=?", orderId)).usingRecursiveComparison().isEqualTo(beforeReservation);
        assertThat(jdbc.queryForMap("select * from inventory where variant_id=?", variant)).usingRecursiveComparison().isEqualTo(beforeInventory);

        // then
        tx.executeWithoutResult(s -> {
            assertEquals(outcome.name(), jdbc.queryForObject("select order_status from orders where order_id=?", String.class, orderId));
            String paymentStatus = switch (outcome) { case PAID -> "DONE"; case CANCELLED -> "ABORTED"; case EXPIRED -> "EXPIRED"; };
            assertEquals(paymentStatus, jdbc.queryForObject("select payment_status from payment where payment_id=?", String.class, paymentId));
            assertEquals(outcome == Outcome.PAID ? "CONFIRMED" : "RELEASED", jdbc.queryForObject("select inventory_reservation_status from inventory_reservation where order_id=?", String.class, orderId));
            assertEquals(outcome == Outcome.PAID ? 8 : 10, jdbc.queryForObject("select total_quantity from inventory where variant_id=?", Integer.class, variant));
        });
    }

    @ParameterizedTest
    @EnumSource(Outcome.class)
    @DisplayName("결제 결과와 재고 처리 후 실패하면 모든 변경이 롤백된다")
    void rollbackAfterAllChanges(Outcome outcome) throws Exception {
        // given
        var tx = new TransactionTemplate(transactionManager);
        long buyer = tx.execute(s -> users.saveAndFlush(User.of("구매자", UUID.randomUUID() + "@example.com", "$2a$10$" + "a".repeat(53), UserRole.BUYER)).getId());
        long variant = tx.execute(s -> {
            Product product = Product.of(1L, "테스트상품", null);
            var item = product.addVariant(10000, List.of());
            product.activateVariant(item);
            product.changeStatus(ProductStatus.ON_SALE);
            products.saveAndFlush(product);
            inventories.saveAndFlush(Inventory.of(item.getId(), 10));
            return item.getId();
        });
        mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON)
                .content(("{\"buyerId\":%d,\"items\":[{\"variantId\":%d,\"quantity\":2}]}").formatted(buyer, variant)))
                .andExpect(status().isCreated());
        var row = jdbc.queryForMap("select order_id, expires_at from orders where buyer_id=?", buyer);
        long orderId = ((Number) row.get("order_id")).longValue();
        LocalDateTime deadline = (LocalDateTime) row.get("expires_at");
        long paymentId = tx.execute(s -> {
            Payment payment = Payment.of(orderId, 20000, UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                    LocalDateTime.now(clock), deadline.plusMinutes(1));
            payment.startApproval(UUID.randomUUID().toString());
            return payments.saveAndFlush(payment).getId();
        });

        var before = tx.execute(s -> List.of(
                jdbc.queryForMap("select * from orders where order_id=?", orderId),
                jdbc.queryForMap("select * from payment where payment_id=?", paymentId),
                jdbc.queryForList("select * from inventory_reservation where order_id=?", orderId),
                jdbc.queryForMap("select * from inventory where variant_id=?", variant)));

        // when
        assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(s -> {
            prepareOrderPaymentResultApi.execute(new PrepareOrderPaymentResultReq(orderId));
            Payment payment = payments.findById(paymentId).orElseThrow();
            switch (outcome) {
                case PAID -> payment.complete();
                case CANCELLED -> payment.abort();
                case EXPIRED -> payment.expireByPgConfirmation();
            }
            var result = applyOrderPaymentResultApi.execute(new ApplyOrderPaymentResultReq(orderId, outcome, 20000,
                    outcome == Outcome.EXPIRED ? deadline : LocalDateTime.now(clock)));
            assertTrue(result.changed());
            if (outcome == Outcome.PAID) confirmInventoryReservationApi.execute(new ConfirmInventoryReservationReq(orderId));
            else releaseInventoryReservationApi.execute(new ReleaseInventoryReservationReq(orderId));
            throw new IllegalStateException("force rollback");
        }));

        // then
        tx.executeWithoutResult(s -> {
            var after = List.of(
                    jdbc.queryForMap("select * from orders where order_id=?", orderId),
                    jdbc.queryForMap("select * from payment where payment_id=?", paymentId),
                    jdbc.queryForList("select * from inventory_reservation where order_id=?", orderId),
                    jdbc.queryForMap("select * from inventory where variant_id=?", variant));
            assertThat(after).usingRecursiveComparison().isEqualTo(before);
            assertEquals("READY", jdbc.queryForObject("select order_status from orders where order_id=?", String.class, orderId));
            assertEquals("IN_PROGRESS", jdbc.queryForObject("select payment_status from payment where payment_id=?", String.class, paymentId));
            assertEquals("RESERVED", jdbc.queryForObject("select inventory_reservation_status from inventory_reservation where order_id=?", String.class, orderId));
            assertEquals(10, jdbc.queryForObject("select total_quantity from inventory where variant_id=?", Integer.class, variant));
        });
    }
    @Test
    @DisplayName("결제 진행 중 일반 취소는 거절되지만 확정 실패는 주문과 예약을 종료한다")
    void confirmedFailureDiffersFromOrdinaryCancellation() throws Exception {
        // given
        var tx = new TransactionTemplate(transactionManager);
        long buyer = tx.execute(s -> users.saveAndFlush(User.of("구매자", UUID.randomUUID() + "@example.com", "$2a$10$" + "a".repeat(53), UserRole.BUYER)).getId());
        long variant = tx.execute(s -> {
            Product product = Product.of(1L, "테스트상품", null);
            var item = product.addVariant(10000, List.of());
            product.activateVariant(item);
            product.changeStatus(ProductStatus.ON_SALE);
            products.saveAndFlush(product);
            inventories.saveAndFlush(Inventory.of(item.getId(), 10));
            return item.getId();
        });
        mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON)
                .content(("{\"buyerId\":%d,\"items\":[{\"variantId\":%d,\"quantity\":2}]}").formatted(buyer, variant)))
                .andExpect(status().isCreated());
        var row = jdbc.queryForMap("select order_id, expires_at from orders where buyer_id=?", buyer);
        long orderId = ((Number) row.get("order_id")).longValue();
        LocalDateTime deadline = (LocalDateTime) row.get("expires_at");
        UUID orderCode = tx.execute(s -> orders.findById(orderId).orElseThrow().getOrderCode());
        long paymentId = tx.execute(s -> {
            Payment payment = Payment.of(orderId, 20000, UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                    LocalDateTime.now(clock), deadline.plusMinutes(1));
            payment.startApproval(UUID.randomUUID().toString());
            return payments.saveAndFlush(payment).getId();
        });

        // when
        var error = assertThrows(BusinessException.class, () -> cancelOrderUseCase.execute(new CancelOrderCommand(buyer, orderCode)));
        // then
        assertEquals(HttpStatus.CONFLICT, error.getErrorCode().getStatus());
        tx.executeWithoutResult(s -> {
            assertEquals("READY", jdbc.queryForObject("select order_status from orders where order_id=?", String.class, orderId));
            assertEquals("IN_PROGRESS", jdbc.queryForObject("select payment_status from payment where payment_id=?", String.class, paymentId));
            assertEquals("RESERVED", jdbc.queryForObject("select inventory_reservation_status from inventory_reservation where order_id=?", String.class, orderId));
        });

        // when
        tx.executeWithoutResult(s -> {
            prepareOrderPaymentResultApi.execute(new PrepareOrderPaymentResultReq(orderId));
            payments.findById(paymentId).orElseThrow().abort();
            assertTrue(applyOrderPaymentResultApi.execute(new ApplyOrderPaymentResultReq(orderId, Outcome.CANCELLED, 20000, LocalDateTime.now(clock))).changed());
            releaseInventoryReservationApi.execute(new ReleaseInventoryReservationReq(orderId));
        });
        // then
        tx.executeWithoutResult(s -> {
            assertEquals("CANCELLED", jdbc.queryForObject("select order_status from orders where order_id=?", String.class, orderId));
            assertEquals("ABORTED", jdbc.queryForObject("select payment_status from payment where payment_id=?", String.class, paymentId));
            assertEquals("RELEASED", jdbc.queryForObject("select inventory_reservation_status from inventory_reservation where order_id=?", String.class, orderId));
        });
    }

    @Test
    @DisplayName("결과 반영 API는 호출자 트랜잭션이 없으면 거절한다")
    void requiresCallerTransaction() {
        // given
        var request = new ApplyOrderPaymentResultReq(1L, Outcome.CANCELLED, 0, LocalDateTime.now(clock));
        // when & then
        assertThrows(IllegalTransactionStateException.class, () -> applyOrderPaymentResultApi.execute(request));
    }

>>>>>>> origin/main
}
