package com.ecommerce.project.order;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.ecommerce.project.inventory.api.ReleaseInventoryReservationApi;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.order.internal.application.command.CreateOrderCommand;
import com.ecommerce.project.order.internal.application.command.CancelOrderCommand;
import com.ecommerce.project.order.internal.application.usecase.CancelOrderUseCase;
import com.ecommerce.project.order.internal.application.command.ExpireOrderCommand;
import com.ecommerce.project.order.internal.application.result.CreateOrderSuccessResult;
import com.ecommerce.project.order.internal.application.usecase.CreateOrderUseCase;
import com.ecommerce.project.order.internal.application.usecase.ExpireOrderUseCase;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import com.ecommerce.project.payment.internal.domain.Payment;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.persist.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@MySqlSpringBootTest
class ExpireOrderIntegrationTest {
    @Autowired CreateOrderUseCase create;
    @Autowired ExpireOrderUseCase expire;
    @Autowired CancelOrderUseCase cancel;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired InventoryRepository inventories;
    @Autowired OrderRepository orders;
    @Autowired PaymentRepository payments;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager manager;
    @MockitoSpyBean ReleaseInventoryReservationApi release;

    record Fixture(long id, LocalDateTime deadline, List<Long> variants, long buyer, UUID code) {}
    TransactionTemplate tx() { return new TransactionTemplate(manager); }
    Fixture order() {
        long buyer = tx().execute(s -> users.saveAndFlush(User.of("구매자", UUID.randomUUID()+"@example.com", "$2a$10$"+"a".repeat(53), UserRole.BUYER)).getId());
        var variants = List.of(variant(), variant());
        var result = assertInstanceOf(CreateOrderSuccessResult.class, create.execute(new CreateOrderCommand(buyer, List.of(new CreateOrderCommand.Item(variants.get(0), 1, 10000L), new CreateOrderCommand.Item(variants.get(1), 2, 10000L)))));
        return new Fixture(result.orderId(), tx().execute(s -> orders.findById(result.orderId()).orElseThrow().getExpiresAt()), variants, buyer, result.orderCode());
    }
    long variant() {
        return tx().execute(s -> {
            var p = Product.of(Math.abs(UUID.randomUUID().getMostSignificantBits()), "테스트상품", null);
            var v = p.addVariant(10000, List.of());
            products.saveAndFlush(p);
            var preparedInventory = Inventory.of(v.getId(), 5);
            preparedInventory.resume();
            inventories.saveAndFlush(preparedInventory);
            return v.getId();
        });
    }
    void payment(Fixture f, String status, boolean late) {
        tx().executeWithoutResult(s -> {
            String key = UUID.randomUUID().toString();
            var p = Payment.of(f.id(), 1000L, key, key, f.deadline().minusHours(1), late ? f.deadline().plusHours(1) : f.deadline());
            if (List.of("ABORTED", "IN_PROGRESS", "UNKNOWN", "DONE").contains(status)) p.startApproval(key);
            if (status.equals("ABORTED")) p.abort();
            if (status.equals("UNKNOWN")) p.markUnknown();
            if (status.equals("DONE")) p.complete();
            if (status.equals("EXPIRED")) p.expire(f.deadline());
            payments.saveAndFlush(p);
        });
    }
    void state(Fixture f, String order, String reservation, PaymentStatus... statuses) {
        tx().executeWithoutResult(s -> {
            assertEquals(order, jdbc.queryForObject("select order_status from orders where order_id = ?", String.class, f.id()));
            assertEquals(List.of(reservation, reservation), jdbc.queryForList("select inventory_reservation_status from inventory_reservation where order_id = ?", String.class, f.id()));
            assertEquals(List.of(statuses), payments.findAllByOrderIdOrderByIdAsc(f.id()).stream().map(Payment::getStatus).toList());
        });
    }
    boolean run(Fixture f, LocalDateTime at) { return expire.execute(new ExpireOrderCommand(f.id(), at)).skipped(); }

    @ParameterizedTest @ValueSource(ints = {0, 1}) @DisplayName("결제 이력 없이 정각과 기한 후 주문이 만료된다")
    void deadline(int seconds) {
        // given
        var f = order();
        // when
        assertTrue(run(f, f.deadline().minusNanos(1000)));
        // then
        state(f, "ACCEPTED", "RESERVED");
        assertFalse(run(f, f.deadline().plusSeconds(seconds)));
        state(f, "EXPIRED", "RELEASED");
    }
    @ParameterizedTest @ValueSource(booleans = {false, true}) @DisplayName("종료 이력은 유지하고 준비 결제만 모두 만료한다")
    void histories(boolean ready) {
        // given
        var f = order(); payment(f, "ABORTED", true); payment(f, "EXPIRED", false);
        if (ready) { payment(f, "READY", false); payment(f, "READY", true); }
        var before = tx().execute(s -> jdbc.queryForList("select * from payment where order_id = ? order by payment_id", f.id()).subList(0, 2));
        // when
        assertFalse(run(f, f.deadline()));
        // then
        var after = tx().execute(s -> jdbc.queryForList("select * from payment where order_id = ? order by payment_id", f.id()).subList(0, 2));
        assertEquals(before, after);
        if (ready) state(f, "EXPIRED", "RELEASED", PaymentStatus.ABORTED, PaymentStatus.EXPIRED, PaymentStatus.EXPIRED, PaymentStatus.EXPIRED);
        else state(f, "EXPIRED", "RELEASED", PaymentStatus.ABORTED, PaymentStatus.EXPIRED);
    }
    @Test @DisplayName("복수의 준비 결제는 각 결제 기한과 관계없이 모두 만료된다")
    void multipleReady() {
        // given
        var f = order(); payment(f, "READY", false); payment(f, "READY", true);
        // when
        assertFalse(run(f, f.deadline()));
        // then
        state(f, "EXPIRED", "RELEASED", PaymentStatus.EXPIRED, PaymentStatus.EXPIRED);
    }
    @ParameterizedTest @ValueSource(strings = {"IN_PROGRESS", "UNKNOWN", "DONE"}) @DisplayName("차단 결제와 준비 결제가 함께 있으면 모두 유지된다")
    void blocked(String status) {
        // given
        var f = order(); payment(f, "READY", true); payment(f, status, true);
        // when
        assertEquals(Boolean.TRUE, tx().execute(s -> orders.findExpiredCandidateIds(f.deadline()).contains(f.id())));
        assertTrue(run(f, f.deadline()));
        // then
        state(f, "ACCEPTED", "RESERVED", PaymentStatus.READY, PaymentStatus.valueOf(status));
    }
    @Test @DisplayName("마감 중 재고는 마지막 예약 해제로 종료된다")
    void closing() {
        // given
        var f = order();
        tx().executeWithoutResult(s -> f.variants().forEach(v -> inventories.findByVariantId(v).orElseThrow().startClosing()));
        // when
        assertFalse(run(f, f.deadline()));
        // then
        state(f, "EXPIRED", "RELEASED");
        tx().executeWithoutResult(s -> f.variants().forEach(v -> assertEquals("CLOSED", inventories.findByVariantId(v).orElseThrow().getStatus().name())));
    }
    @Test @DisplayName("실제 결제 만료와 예약 해제 후 실패하면 전체 롤백된다")
    void rollback() {
        // given
        var f = order(); payment(f, "READY", false); payment(f, "READY", true);
        tx().executeWithoutResult(s -> f.variants().forEach(v -> inventories.findByVariantId(v).orElseThrow().startClosing()));
        doAnswer(i -> { i.callRealMethod(); throw new IllegalStateException("해제 후 실패"); }).when((ReleaseInventoryReservationApi) AopTestUtils.getUltimateTargetObject(release)).execute(any());
        // when & then
        assertThrows(IllegalStateException.class, () -> run(f, f.deadline()));
        state(f, "ACCEPTED", "RESERVED", PaymentStatus.READY, PaymentStatus.READY);
        tx().executeWithoutResult(s -> f.variants().forEach(v -> assertEquals("CLOSING", inventories.findByVariantId(v).orElseThrow().getStatus().name())));
    }
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("취소 또는 만료와 중복 만료가 경합하면 예약은 한 번만 해제된다")
    void concurrentTermination(boolean cancelWins) throws Exception {
        // given
        var f = order();
        var enteredRelease = new CountDownLatch(1);
        var allowRelease = new CountDownLatch(1);
        var target = (ReleaseInventoryReservationApi) AopTestUtils.getUltimateTargetObject(release);
        clearInvocations(target);
        doAnswer(invocation -> {
            enteredRelease.countDown();
            if (!allowRelease.await(15, TimeUnit.SECONDS)) throw new IllegalStateException("경합 대기 시간 초과");
            return invocation.callRealMethod();
        }).when(target).execute(any());
        var executor = Executors.newFixedThreadPool(2);
        try {
            // when
            var winner = executor.submit(() -> {
                if (cancelWins) cancel.execute(new CancelOrderCommand(f.buyer(), f.code()));
                else assertFalse(run(f, f.deadline()));
            });
            assertTrue(enteredRelease.await(15, TimeUnit.SECONDS));
            var loser = executor.submit(() -> run(f, f.deadline()));
            long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            boolean waiting = false;
            while (System.nanoTime() < until && !waiting) {
                waiting = jdbc.queryForObject("select count(*) from information_schema.processlist where id <> connection_id() and lower(info) like '%for update%'", Integer.class) > 0;
                if (!waiting) Thread.yield();
            }
            assertTrue(waiting, "두 번째 트랜잭션이 MySQL 잠금을 기다려야 한다");
            allowRelease.countDown();
            winner.get(15, TimeUnit.SECONDS);
            assertTrue(loser.get(15, TimeUnit.SECONDS));
            // then
            state(f, cancelWins ? "CANCELLED" : "EXPIRED", "RELEASED");
            verify(target, times(1)).execute(any());
        } finally {
            allowRelease.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(15, TimeUnit.SECONDS));
            reset(target);
        }
    }

}
