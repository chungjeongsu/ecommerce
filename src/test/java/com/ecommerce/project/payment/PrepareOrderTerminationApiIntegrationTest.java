package com.ecommerce.project.payment;

import static org.junit.jupiter.api.Assertions.*;

import com.ecommerce.project.payment.api.PrepareOrderTerminationApi;
import com.ecommerce.project.payment.api.request.PrepareOrderTerminationReq;
import com.ecommerce.project.payment.api.request.PrepareOrderTerminationReq.Purpose;
import com.ecommerce.project.payment.internal.application.PrepareOrderTerminationApiImpl;
import com.ecommerce.project.payment.internal.domain.Payment;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import com.ecommerce.project.support.MySqlDataJpaTest;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@MySqlDataJpaTest
@Import(PrepareOrderTerminationApiImpl.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PrepareOrderTerminationApiIntegrationTest {
    @Autowired PaymentRepository repository;
    @Autowired PrepareOrderTerminationApi api;
    @Autowired PlatformTransactionManager transactionManager;

    @Test
    @DisplayName("호출자 트랜잭션이 실패하면 모든 준비 결제의 만료가 롤백된다")
    void expirationRollsBackWithCaller() {
        // given
        var now = LocalDateTime.of(2026, 11, 26, 10, 0);
        var tx = new TransactionTemplate(transactionManager);
        var ids = tx.execute(s -> java.util.List.of(
                repository.saveAndFlush(Payment.of(990031L, 1000L, "rollback-pg-1", "rollback-key-1", now.minusMinutes(1), now.plusMinutes(5))).getId(),
                repository.saveAndFlush(Payment.of(990031L, 1000L, "rollback-pg-2", "rollback-key-2", now.minusMinutes(1), now.plusMinutes(5))).getId()));
        try {
            // when
            assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(s -> {
                api.prepare(new PrepareOrderTerminationReq(990031L, Purpose.EXPIRE, now, now));
                repository.flush();
                throw new IllegalStateException("후속 처리 실패");
            }));
            // then
            tx.executeWithoutResult(s -> ids.forEach(id -> assertEquals(PaymentStatus.READY, repository.findById(id).orElseThrow().getStatus())));
        } finally {
            tx.executeWithoutResult(s -> repository.deleteAllById(ids));
        }
    }
    @Test
    @DisplayName("결제 이력 잠금은 다른 트랜잭션의 상태 변경을 직렬화한다")
    void paymentLockSerializesUpdates() throws Exception {
        // given
        var now = LocalDateTime.of(2026, 11, 26, 10, 0);
        var tx = new TransactionTemplate(transactionManager);
        Long id = tx.execute(s -> repository.saveAndFlush(Payment.of(990032L, 1000L,
                "lock-pg-1", "lock-key-1", now.minusMinutes(1), now.plusMinutes(5))).getId());
        var locked = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        var started = new java.util.concurrent.CountDownLatch(1);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            // when
            var first = pool.submit(() -> tx.executeWithoutResult(s -> {
                api.prepare(new PrepareOrderTerminationReq(990032L, Purpose.CANCEL, now, now));
                locked.countDown();
                try { if (!release.await(10, java.util.concurrent.TimeUnit.SECONDS)) throw new IllegalStateException("대기 시간 초과"); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
            }));
            assertTrue(locked.await(10, java.util.concurrent.TimeUnit.SECONDS));
            var second = pool.submit(() -> tx.executeWithoutResult(s -> {
                started.countDown();
                var payment = repository.findById(id).orElseThrow();
                payment.startApproval("lock-payment-key");
                repository.flush();
            }));
            assertTrue(started.await(10, java.util.concurrent.TimeUnit.SECONDS));
            // then
            assertThrows(java.util.concurrent.TimeoutException.class, () -> second.get(500, java.util.concurrent.TimeUnit.MILLISECONDS));
            release.countDown();
            first.get(10, java.util.concurrent.TimeUnit.SECONDS);
            second.get(10, java.util.concurrent.TimeUnit.SECONDS);
            tx.executeWithoutResult(s -> assertEquals(PaymentStatus.IN_PROGRESS, repository.findById(id).orElseThrow().getStatus()));
        } finally {
            release.countDown();
            pool.shutdownNow();
            tx.executeWithoutResult(s -> repository.deleteById(id));
        }
    }

    @Test
    @DisplayName("과거 확인 불가 결제가 있으면 최신 실패 이력과 준비 결제가 있어도 만료하지 않는다")
    void unknownHistoryBlocksExpiration() {
        // given
        var now = LocalDateTime.of(2026, 11, 26, 10, 0);
        var tx = new TransactionTemplate(transactionManager);
        var ids = tx.execute(s -> {
            var unknown = Payment.of(990033L, 1000L, "mixed-pg-1", "mixed-key-1", now.minusMinutes(1), now.plusMinutes(5));
            unknown.startApproval("mixed-payment-1");
            unknown.markUnknown();
            var ready = Payment.of(990033L, 1000L, "mixed-pg-2", "mixed-key-2", now.minusMinutes(1), now.plusMinutes(5));
            var aborted = Payment.of(990033L, 1000L, "mixed-pg-3", "mixed-key-3", now.minusMinutes(1), now.plusMinutes(5));
            aborted.startApproval("mixed-payment-3");
            aborted.abort();
            return java.util.List.of(repository.saveAndFlush(unknown).getId(), repository.saveAndFlush(ready).getId(), repository.saveAndFlush(aborted).getId());
        });
        try {
            // when
            var result = tx.execute(s -> api.prepare(new PrepareOrderTerminationReq(990033L, Purpose.EXPIRE, now, now)));
            // then
            assertFalse(result.allowed());
            tx.executeWithoutResult(s -> {
                assertEquals(PaymentStatus.UNKNOWN, repository.findById(ids.get(0)).orElseThrow().getStatus());
                assertEquals(PaymentStatus.READY, repository.findById(ids.get(1)).orElseThrow().getStatus());
                assertEquals(PaymentStatus.ABORTED, repository.findById(ids.get(2)).orElseThrow().getStatus());
            });
        } finally {
            tx.executeWithoutResult(s -> repository.deleteAllById(ids));
        }
    }

    @Test
    @DisplayName("주문 기한에 도달하면 결제별 기한과 무관하게 모든 준비 결제를 보존한다")
    void expiresReadyPaymentsRegardlessOfTheirDeadlines() {
        // given
        var now = LocalDateTime.of(2026, 11, 26, 10, 0);
        var tx = new TransactionTemplate(transactionManager);
        var ids = tx.execute(s -> {
            var result = new java.util.ArrayList<Long>();
            for (int i = 0; i < 2; i++) {
                var payment = Payment.of(990034L, 1000L, "deadline-pg-" + i, "deadline-key-" + i,
                        now.minusHours(1), now.plusMinutes(i - 1));
                result.add(repository.saveAndFlush(payment).getId());
            }
            return result;
        });
        try {
            // when
            var result = tx.execute(s -> api.prepare(new PrepareOrderTerminationReq(990034L, Purpose.EXPIRE, now, now)));
            // then
            assertTrue(result.allowed());
            tx.executeWithoutResult(s -> ids.forEach(id -> assertEquals(PaymentStatus.READY, repository.findById(id).orElseThrow().getStatus())));
        } finally {
            tx.executeWithoutResult(s -> repository.deleteAllById(ids));
        }
    }

    @Test
    @DisplayName("승인 진행 결제가 있으면 준비 결제를 만료하지 않고 차단한다")
    void inProgressBlocksExpirationWithoutPartialExpiry() {
        assertBlockingHistory(false);
    }

    @Test
    @DisplayName("성공한 결제가 있으면 준비 결제를 만료하지 않고 차단한다")
    void doneBlocksExpirationWithoutPartialExpiry() {
        assertBlockingHistory(true);
    }

    private void assertBlockingHistory(boolean done) {
        // given
        var now = LocalDateTime.of(2026, 11, 26, 10, 0);
        var tx = new TransactionTemplate(transactionManager);
        long orderId = done ? 990036L : 990035L;
        String prefix = done ? "done-block" : "progress-block";
        var ids = tx.execute(s -> {
            var ready = Payment.of(orderId, 1000L, prefix + "-ready", prefix + "-ready-key", now.minusMinutes(1), now.plusMinutes(5));
            var blocking = Payment.of(orderId, 1000L, prefix + "-blocking", prefix + "-blocking-key", now.minusMinutes(1), now.plusMinutes(5));
            blocking.startApproval(prefix + "-payment");
            if (done) blocking.complete();
            return java.util.List.of(repository.saveAndFlush(ready).getId(), repository.saveAndFlush(blocking).getId());
        });
        try {
            // when
            var result = tx.execute(s -> api.prepare(new PrepareOrderTerminationReq(orderId, Purpose.EXPIRE, now, now.minusSeconds(1))));
            // then
            assertFalse(result.allowed());
            assertEquals(done ? com.ecommerce.project.payment.api.response.PrepareOrderTerminationRes.BlockingReason.PAYMENT_COMPLETED
                    : com.ecommerce.project.payment.api.response.PrepareOrderTerminationRes.BlockingReason.PG_RESULT_REQUIRED, result.blockingReason());
            tx.executeWithoutResult(s -> {
                assertEquals(PaymentStatus.READY, repository.findById(ids.get(0)).orElseThrow().getStatus());
                assertEquals(done ? PaymentStatus.DONE : PaymentStatus.IN_PROGRESS, repository.findById(ids.get(1)).orElseThrow().getStatus());
            });
        } finally {
            tx.executeWithoutResult(s -> repository.deleteAllById(ids));
        }
    }

    @Test
    @DisplayName("결제 이력이 없으면 취소와 만료를 허용하고 이력을 생성하지 않는다")
    void noHistoryAllowsTerminationWithoutCreatingPayments() {
        // given
        var now = LocalDateTime.of(2026, 11, 26, 10, 0);
        var tx = new TransactionTemplate(transactionManager);
        long orderId = 990037L;
        for (var purpose : Purpose.values()) {
            // when
            var result = tx.execute(s -> api.prepare(new PrepareOrderTerminationReq(orderId, purpose, now, now)));
            // then
            assertTrue(result.allowed());
            tx.executeWithoutResult(s -> assertTrue(repository.findAllByOrderIdOrderByIdAsc(orderId).isEmpty()));
        }
    }

    @Test
    @DisplayName("종료된 결제 이력만 있으면 취소와 만료를 허용하고 저장 정보를 보존한다")
    void terminalHistoryAllowsTerminationWithoutChanges() {
        // given
        var now = LocalDateTime.of(2026, 11, 26, 10, 0);
        var tx = new TransactionTemplate(transactionManager);
        long orderId = 990038L;
        var ids = tx.execute(s -> {
            var aborted = Payment.of(orderId, 1234L, "terminal-aborted", "terminal-aborted-idem", now.minusHours(1), now.plusHours(1));
            aborted.startApproval("terminal-payment-key");
            aborted.abort();
            var expired = Payment.of(orderId, 5678L, "terminal-expired", "terminal-expired-idem", now.minusHours(1), now);
            expired.expire(now);
            return java.util.List.of(repository.saveAndFlush(aborted).getId(), repository.saveAndFlush(expired).getId());
        });
        try {
            for (var purpose : Purpose.values()) {
                // when
                var result = tx.execute(s -> api.prepare(new PrepareOrderTerminationReq(orderId, purpose, now, now)));
                // then
                assertTrue(result.allowed());
                tx.executeWithoutResult(s -> {
                    var payments = repository.findAllByOrderIdOrderByIdAsc(orderId);
                    assertEquals(2, payments.size());
                    var aborted = repository.findById(ids.get(0)).orElseThrow();
                    var expired = repository.findById(ids.get(1)).orElseThrow();
                    assertEquals(PaymentStatus.ABORTED, aborted.getStatus());
                    assertEquals(1234L, aborted.getAmount());
                    assertEquals("terminal-aborted", aborted.getPgOrderId());
                    assertEquals("terminal-aborted-idem", aborted.getPgApprovalIdempotencyKey());
                    assertEquals("terminal-payment-key", aborted.getPgPaymentKey());
                    assertEquals(now.minusHours(1), aborted.getCreatedAt());
                    assertEquals(now.plusHours(1), aborted.getExpiresAt());
                    assertEquals(orderId, aborted.getOrderId());
                    assertEquals(PaymentStatus.EXPIRED, expired.getStatus());
                    assertEquals(5678L, expired.getAmount());
                    assertEquals("terminal-expired", expired.getPgOrderId());
                    assertEquals("terminal-expired-idem", expired.getPgApprovalIdempotencyKey());
                    assertNull(expired.getPgPaymentKey());
                    assertEquals(now.minusHours(1), expired.getCreatedAt());
                    assertEquals(now, expired.getExpiresAt());
                    assertEquals(orderId, expired.getOrderId());
                });
            }
        } finally {
            tx.executeWithoutResult(s -> repository.deleteAllById(ids));
        }
    }

    @Test
    @DisplayName("조회 API는 호출자가 변경한 결제 상태를 보존하고 호출자 실패 시 함께 롤백한다")
    void preservesCallerChangesAndRollback() {
        // given
        var now = LocalDateTime.of(2026,11,26,10,0);
        var tx = new TransactionTemplate(transactionManager);
        long orderId=990039L;
        long id=tx.execute(state -> repository.saveAndFlush(Payment.of(orderId,100,"caller-pg","caller-idem",now.minusHours(1),now.plusHours(1))).getId());
        try {
            // when & then
            assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(state -> {
                var payment=repository.findById(id).orElseThrow();
                payment.startApproval("caller-key");
                assertFalse(api.prepare(new PrepareOrderTerminationReq(orderId,Purpose.EXPIRE,now,now)).allowed());
                assertEquals(PaymentStatus.IN_PROGRESS,payment.getStatus());
                throw new IllegalStateException("caller rollback");
            }));
            tx.executeWithoutResult(state -> assertEquals(PaymentStatus.READY,repository.findById(id).orElseThrow().getStatus()));
            tx.executeWithoutResult(state -> {
                var payment=repository.findById(id).orElseThrow();
                payment.startApproval("caller-key");
                payment.abort();
                assertTrue(api.prepare(new PrepareOrderTerminationReq(orderId,Purpose.EXPIRE,now,now)).allowed());
                assertEquals(PaymentStatus.ABORTED,payment.getStatus());
            });
            tx.executeWithoutResult(state -> assertEquals(PaymentStatus.ABORTED,repository.findById(id).orElseThrow().getStatus()));
        } finally { tx.executeWithoutResult(state -> repository.deleteById(id)); }
    }

}
