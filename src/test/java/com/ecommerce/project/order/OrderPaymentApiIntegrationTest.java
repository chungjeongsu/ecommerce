package com.ecommerce.project.order;

import static org.junit.jupiter.api.Assertions.*;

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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@MySqlSpringBootTest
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
}
