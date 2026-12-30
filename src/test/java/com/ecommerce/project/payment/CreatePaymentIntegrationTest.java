package com.ecommerce.project.payment;

import static org.junit.jupiter.api.Assertions.*;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.order.api.GetPaymentOrderApi;
import com.ecommerce.project.order.api.request.GetPaymentOrderReq;
import com.ecommerce.project.payment.internal.application.command.CreatePaymentCommand;
import com.ecommerce.project.payment.internal.application.usecase.CreatePaymentUseCase;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@MySqlSpringBootTest
class CreatePaymentIntegrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired PaymentRepository payments;
    @Autowired CreatePaymentUseCase create;
    @Autowired GetPaymentOrderApi getOrder;
    @Autowired PlatformTransactionManager manager;

    @Test
    @DisplayName("결제 생성은 실제 DB에 저장하고 성공 반영과 같은 주문 잠금으로 직렬화한다")
    void creationAndCompletionUseSameOrderLock() throws Exception {
        // given
        var tx = new TransactionTemplate(manager);
        var now = LocalDateTime.now();
        var email = UUID.randomUUID() + "@test.com";
        jdbc.update("INSERT INTO users (name, email, password_hash, user_role, user_status) VALUES (?, ?, ?, 'BUYER', 'ACTIVE')", "구매자", email, "$2a$10$" + "a".repeat(53));
        var buyerId = jdbc.queryForObject("SELECT user_id FROM users WHERE email = ? AND user_role = 'BUYER'", Long.class, email);
        var orderCode = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO orders (order_code, buyer_id, order_status, created_at, expires_at) VALUES (UNHEX(REPLACE(?, '-', '')), ?, 'ACCEPTED', ?, ?)", orderCode, buyerId, now, now.plusHours(1));
        var orderId = jdbc.queryForObject("SELECT order_id FROM orders WHERE order_code = UNHEX(REPLACE(?, '-', ''))", Long.class, orderCode);
        jdbc.update("INSERT INTO order_item (order_id, variant_id, product_name, unit_price, quantity) VALUES (?, 1, '상품', 10000, 1)", orderId);
        long item = jdbc.queryForObject("SELECT order_item_id FROM order_item WHERE order_id=?", Long.class, orderId);
        jdbc.update("INSERT INTO inventory(variant_id,total_quantity,inventory_status) VALUES (1,10,'ACTIVE')");
        long inventory = jdbc.queryForObject("SELECT inventory_id FROM inventory WHERE variant_id=1", Long.class);
        jdbc.update("INSERT INTO inventory_reservation(inventory_id,order_id,order_item_id,quantity,inventory_reservation_status) VALUES (?,?,?,1,'RESERVED')", inventory,orderId,item);
        var first = create.execute(new CreatePaymentCommand(buyerId, orderId, 10000L));
        assertEquals(PaymentStatus.READY, tx.execute(s -> payments.findById(first.paymentId()).orElseThrow().getStatus()));
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var completion = executor.submit(() -> tx.executeWithoutResult(s -> {
                getOrder.execute(new GetPaymentOrderReq(orderId));
                var payment = payments.findById(first.paymentId()).orElseThrow();
                payment.startApproval("test-key-" + UUID.randomUUID());
                payment.complete();
                payments.saveAndFlush(payment);
                locked.countDown();
                try { if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("timeout"); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
            }));
            assertTrue(locked.await(10, TimeUnit.SECONDS));
            // when
            var competing = executor.submit(() -> create.execute(new CreatePaymentCommand(buyerId, orderId, 10000L)));
            // then
            assertThrows(TimeoutException.class, () -> competing.get(300, TimeUnit.MILLISECONDS));
            release.countDown();
            completion.get(10, TimeUnit.SECONDS);
            var failure = assertThrows(ExecutionException.class, () -> competing.get(10, TimeUnit.SECONDS));
            assertInstanceOf(BusinessException.class, failure.getCause());
            assertEquals(PaymentStatus.DONE, tx.execute(s -> payments.findById(first.paymentId()).orElseThrow().getStatus()));
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }
    @Test
    @DisplayName("결제 생성의 바깥 트랜잭션이 커밋될 때까지 주문 잠금을 유지한다")
    void creationHoldsOrderLockUntilOuterCommit() throws Exception {
        // given
        var tx = new TransactionTemplate(manager);
        var now = LocalDateTime.now();
        var email = UUID.randomUUID() + "@test.com";
        jdbc.update("INSERT INTO users (name, email, password_hash, user_role, user_status) VALUES (?, ?, ?, 'BUYER', 'ACTIVE')", "구매자", email, "$2a$10$" + "a".repeat(53));
        var buyerId = jdbc.queryForObject("SELECT user_id FROM users WHERE email = ? AND user_role = 'BUYER'", Long.class, email);
        var orderCode = UUID.randomUUID().toString();
        jdbc.update("INSERT INTO orders (order_code, buyer_id, order_status, created_at, expires_at) VALUES (UNHEX(REPLACE(?, '-', '')), ?, 'ACCEPTED', ?, ?)", orderCode, buyerId, now, now.plusHours(1));
        var orderId = jdbc.queryForObject("SELECT order_id FROM orders WHERE order_code = UNHEX(REPLACE(?, '-', ''))", Long.class, orderCode);
        jdbc.update("INSERT INTO order_item (order_id, variant_id, product_name, unit_price, quantity) VALUES (?, 1, '상품', 10000, 1)", orderId);
        long item = jdbc.queryForObject("SELECT order_item_id FROM order_item WHERE order_id=?", Long.class, orderId);
        jdbc.update("INSERT INTO inventory(variant_id,total_quantity,inventory_status) VALUES (1,10,'ACTIVE')");
        long inventory = jdbc.queryForObject("SELECT inventory_id FROM inventory WHERE variant_id=1", Long.class);
        jdbc.update("INSERT INTO inventory_reservation(inventory_id,order_id,order_item_id,quantity,inventory_reservation_status) VALUES (?,?,?,1,'RESERVED')", inventory,orderId,item);
        var created = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var attempting = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var outer = executor.submit(() -> tx.executeWithoutResult(s -> {
                create.execute(new CreatePaymentCommand(buyerId, orderId, 10000L));
                created.countDown();
                try { if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("timeout"); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
            }));
            assertTrue(created.await(10, TimeUnit.SECONDS));
            // when
            var competing = executor.submit(() -> tx.execute(s -> {
                attempting.countDown();
                return getOrder.execute(new GetPaymentOrderReq(orderId));
            }));
            assertTrue(attempting.await(10, TimeUnit.SECONDS));
            // then
            assertThrows(TimeoutException.class, () -> competing.get(300, TimeUnit.MILLISECONDS));
            release.countDown();
            outer.get(10, TimeUnit.SECONDS);
            assertNotNull(competing.get(10, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }
}
