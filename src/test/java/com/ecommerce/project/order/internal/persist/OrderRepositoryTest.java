package com.ecommerce.project.order.internal.persist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ecommerce.project.order.internal.domain.Order;
import com.ecommerce.project.order.internal.domain.OrderItem;
import com.ecommerce.project.support.MySqlDataJpaTest;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@MySqlDataJpaTest
class OrderRepositoryTest {

    @Test
    @DisplayName("존재하지 않는 주문은 잠금 조회에서 반환하지 않는다")
    void missing_order_is_not_returned_by_locking_query() {
        // given
        Long missingId = Long.MAX_VALUE;

        // when
        var result = orderRepository.findByIdForUpdate(missingId);

        // then
        assertTrue(result.isEmpty());
    }

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private OrderRepository orderRepository;

    @Test
    @DisplayName("주문 Repository로 주문과 주문 항목을 함께 저장하고 조회할 수 있다")
    void order_and_items_can_be_saved_and_found() {
        // given
        UUID orderCode = UUID.randomUUID();
        LocalDateTime createdAt = LocalDateTime.of(2026, 11, 25, 10, 0);
        Order order = Order.of(
                orderCode,
                10L,
                List.of(
                        OrderItem.of(1L, "노트북 거치대", "색상: 실버", 30_000L, 2),
                        OrderItem.of(2L, "키보드", null, 100_000L, 1)
                ),
                createdAt,
                createdAt.plusMinutes(15)
        );

        // when
        Order savedOrder = orderRepository.saveAndFlush(order);
        Long orderId = savedOrder.getId();
        entityManager.clear();
        Order foundOrder = orderRepository.findById(orderId).orElseThrow();

        // then
        assertNotNull(orderId);
        assertEquals(orderCode, foundOrder.getOrderCode());
        assertEquals(2, foundOrder.getItems().size());
        assertEquals(160_000L, foundOrder.getTotalAmount());
    }
<<<<<<< HEAD
    @Test
    @DisplayName("잠금 조회로 주문 항목과 금액을 읽는다")
    void locking_query_loads_order_items() {
        // given
        var now = LocalDateTime.of(2026, 11, 25, 10, 0);
        var order = Order.of(UUID.randomUUID(), 10L, List.of(
                OrderItem.of(1L, "상품", "옵션", 30_000L, 2),
                OrderItem.of(2L, "상품2", null, 100_000L, 1)), now, now.plusMinutes(15));
        Long id = orderRepository.saveAndFlush(order).getId();
        entityManager.clear();
        // when
        var found = orderRepository.findByIdForUpdate(id).orElseThrow();
        // then
        assertEquals(2, found.getItems().size());
        assertEquals(160_000L, found.getTotalAmount());
=======

    @Test
    @DisplayName("주문 번호로 잠근 주문과 항목을 조회한다")
    void findsLockedOrderByCode() {
        // given
        var code = UUID.randomUUID();
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        orderRepository.saveAndFlush(Order.of(code, 1L, List.of(OrderItem.of(1L, "상품", "", 100L, 1)), now, now.plusMinutes(10)));
        entityManager.clear();
        // when
        var order = orderRepository.findByOrderCode(code).orElseThrow();
        // then
        assertEquals(code, order.getOrderCode());
        assertEquals(1, order.getItems().size());
    }

    @Test
    @DisplayName("존재하지 않는 주문 번호는 조회되지 않는다")
    void missingOrderIsEmpty() {
        // given
        var code = UUID.randomUUID();
        // when
        var result = orderRepository.findByOrderCode(code);
        // then
        org.junit.jupiter.api.Assertions.assertTrue(result.isEmpty());
    }

    @Autowired
    private org.springframework.transaction.PlatformTransactionManager transactionManager;

    @Test
    @org.springframework.transaction.annotation.Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    @DisplayName("같은 주문의 비관 잠금은 선행 트랜잭션 커밋까지 대기한다")
    void lockWaitsUntilCommit() throws Exception {
        // given
        var code = UUID.randomUUID();
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        var tx = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> orderRepository.saveAndFlush(Order.of(code, 1L, List.of(OrderItem.of(1L, "상품", "", 100L, 1)), now, now.plusMinutes(10))));
        var locked = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        var attempting = new java.util.concurrent.CountDownLatch(1);
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> tx.executeWithoutResult(status -> {
                orderRepository.findByOrderCode(code).orElseThrow();
                locked.countDown();
                try { if (!release.await(10, java.util.concurrent.TimeUnit.SECONDS)) throw new AssertionError("release timeout"); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new RuntimeException(e); }
            }));
            org.junit.jupiter.api.Assertions.assertTrue(locked.await(10, java.util.concurrent.TimeUnit.SECONDS));
            // when
            var second = executor.submit(() -> tx.execute(status -> {
                attempting.countDown();
                return orderRepository.findByOrderCode(code).orElseThrow().getOrderCode();
            }));
            org.junit.jupiter.api.Assertions.assertTrue(attempting.await(10, java.util.concurrent.TimeUnit.SECONDS));
            // then
            org.junit.jupiter.api.Assertions.assertThrows(java.util.concurrent.TimeoutException.class, () -> second.get(500, java.util.concurrent.TimeUnit.MILLISECONDS));
            release.countDown();
            first.get(10, java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(code, second.get(10, java.util.concurrent.TimeUnit.SECONDS));
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }
    @Test
    @DisplayName("식별자로 잠근 주문을 조회하고 없는 주문은 비어 있다")
    void findsLockedById() {
        // given
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        var saved = orderRepository.saveAndFlush(Order.of(UUID.randomUUID(), 1L, List.of(OrderItem.of(1L, "상품", "", 100L, 1)), now, now.plusMinutes(1)));
        var id = saved.getId();
        entityManager.clear();
        // when
        var found = orderRepository.findLockedById(id);
        var missing = orderRepository.findLockedById(-1L);
        // then
        assertEquals(id, found.orElseThrow().getId());
        org.junit.jupiter.api.Assertions.assertTrue(missing.isEmpty());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    @DisplayName("동일 식별자 잠금은 선행 트랜잭션이 끝날 때까지 기다린다")
    void idLockWaitsUntilCommit() throws Exception {
        // given
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        var tx = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
        var id = tx.execute(status -> orderRepository.saveAndFlush(Order.of(UUID.randomUUID(), 1L, List.of(OrderItem.of(1L, "상품", "", 100L, 1)), now, now.plusMinutes(1))).getId());
        var locked = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        var attempting = new java.util.concurrent.CountDownLatch(1);
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> tx.executeWithoutResult(status -> {
                orderRepository.findLockedById(id).orElseThrow();
                locked.countDown();
                try { if (!release.await(10, java.util.concurrent.TimeUnit.SECONDS)) throw new AssertionError("release timeout"); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new RuntimeException(e); }
            }));
            org.junit.jupiter.api.Assertions.assertTrue(locked.await(10, java.util.concurrent.TimeUnit.SECONDS));
            // when
            var second = executor.submit(() -> tx.execute(status -> {
                attempting.countDown();
                return orderRepository.findLockedById(id).orElseThrow().getId();
            }));
            org.junit.jupiter.api.Assertions.assertTrue(attempting.await(10, java.util.concurrent.TimeUnit.SECONDS));
            // then
            org.junit.jupiter.api.Assertions.assertThrows(java.util.concurrent.TimeoutException.class, () -> second.get(500, java.util.concurrent.TimeUnit.MILLISECONDS));
            release.countDown();
            first.get(10, java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(id, second.get(10, java.util.concurrent.TimeUnit.SECONDS));
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }
    @Test
    @DisplayName("만료 후보는 준비 상태와 기한을 만족하며 기한과 식별자 순으로 조회된다")
    void findsExpiredCandidatesInOrder() {
        // given
        var now = LocalDateTime.of(2026, 1, 1, 12, 0);
        var created = now.minusDays(2);
        var first = orderRepository.save(Order.of(UUID.randomUUID(), 1L, List.of(OrderItem.of(1L, "테스트상품", "", 100L, 1)), created, now));
        var second = orderRepository.save(Order.of(UUID.randomUUID(), 1L, List.of(OrderItem.of(1L, "테스트상품", "", 100L, 1)), created, now));
        var older = orderRepository.save(Order.of(UUID.randomUUID(), 1L, List.of(OrderItem.of(1L, "테스트상품", "", 100L, 1)), created, now.minusHours(1)));
        var cancelled = Order.of(UUID.randomUUID(), 1L, List.of(OrderItem.of(1L, "테스트상품", "", 100L, 1)), created, now);
        cancelled.cancel();
        orderRepository.save(cancelled);
        orderRepository.saveAndFlush(Order.of(UUID.randomUUID(), 1L, List.of(OrderItem.of(1L, "테스트상품", "", 100L, 1)), created, now.plusHours(1)));
        entityManager.clear();
        // when
        var ids = orderRepository.findExpiredCandidateIds(now);
        // then
        assertEquals(List.of(older.getId(), first.getId(), second.getId()), ids);
    }

    @Test
    @DisplayName("만료 후보가 없으면 빈 목록을 반환한다")
    void noExpiredCandidates() {
        // given
        var now = LocalDateTime.of(2026, 1, 1, 12, 0);
        // when
        var ids = orderRepository.findExpiredCandidateIds(now);
        // then
        assertEquals(List.of(), ids);
>>>>>>> origin/main
    }
}
