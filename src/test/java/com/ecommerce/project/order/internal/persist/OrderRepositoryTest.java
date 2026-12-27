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
    }
}
