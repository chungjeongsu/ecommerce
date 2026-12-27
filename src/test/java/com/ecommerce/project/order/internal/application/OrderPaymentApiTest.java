package com.ecommerce.project.order.internal.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.order.api.request.*;
import com.ecommerce.project.order.api.response.PaymentOrderStatus;
import com.ecommerce.project.order.internal.domain.Order;
import com.ecommerce.project.order.internal.domain.OrderItem;
import com.ecommerce.project.order.internal.domain.OrderStatus;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class OrderPaymentApiTest {
    @Test
    @DisplayName("조회는 주문 당시 금액과 상태를 반환한다")
    void getsPaymentOrder() {
        // given
        var repository = mock(OrderRepository.class);
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        var order = Order.of(UUID.randomUUID(), 10L, List.of(OrderItem.of(1L, "상품", "옵션", 10000, 3)), now, now.plusMinutes(10));
        ReflectionTestUtils.setField(order, "id", 1L);
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        // when
        var result = new GetPaymentOrderApiImpl(repository).execute(new GetPaymentOrderReq(1L));
        // then
        assertEquals(1L, result.orderId());
        assertEquals(now.plusMinutes(10), result.expiresAt());
        assertEquals(30000, result.totalAmount());
        assertEquals(10L, result.buyerId());
        assertEquals(PaymentOrderStatus.READY, result.status());
        assertEquals(OrderStatus.READY, order.getStatus());
    }

    @Test
    @DisplayName("결제 완료 후 반복 상태 변경은 거부된다")
    void paidOrderRejectsRepeatedTransition() {
        // given
        var repository = mock(OrderRepository.class);
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        var order = Order.of(UUID.randomUUID(), 10L, List.of(OrderItem.of(1L, "상품", "옵션", 10000, 1)), now, now.plusMinutes(10));
        ReflectionTestUtils.setField(order, "id", 1L);
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        var api = new MarkOrderPaidApiImpl(repository);
        // when
        var result = api.execute(new MarkOrderPaidReq(1L));
        // then
        assertEquals(1L, result.orderId());
        assertEquals(PaymentOrderStatus.PAID, result.status());
        assertEquals(OrderStatus.PAID, order.getStatus());
        assertThrows(BusinessException.class, () -> api.execute(new MarkOrderPaidReq(1L)));
        assertThrows(BusinessException.class, () -> new CancelOrderByPaymentApiImpl(repository).execute(new CancelOrderByPaymentReq(1L)));
    }

    @Test
    @DisplayName("준비 상태 주문을 결제 실패로 취소한다")
    void cancelsReadyOrder() {
        // given
        var repository = mock(OrderRepository.class);
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        var order = Order.of(UUID.randomUUID(), 10L, List.of(OrderItem.of(1L, "상품", "옵션", 10000, 1)), now, now.plusMinutes(10));
        ReflectionTestUtils.setField(order, "id", 1L);
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        // when
        var result = new CancelOrderByPaymentApiImpl(repository).execute(new CancelOrderByPaymentReq(1L));
        // then
        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        assertEquals(1L, result.orderId());
        assertEquals(PaymentOrderStatus.CANCELLED, result.status());
    }

    @Test
    @DisplayName("주문 만료는 기한 전에는 거부하고 기한에는 허용한다")
    void expiresAtDeadline() {
        // given
        var repository = mock(OrderRepository.class);
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        var deadline = now.plusMinutes(10);
        var order = Order.of(UUID.randomUUID(), 10L, List.of(OrderItem.of(1L, "상품", "옵션", 10000, 1)), now, deadline);
        ReflectionTestUtils.setField(order, "id", 1L);
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        var api = new ExpireOrderByPaymentApiImpl(repository);
        // when & then
        assertThrows(BusinessException.class, () -> api.execute(new ExpireOrderByPaymentReq(1L, deadline.minusNanos(1))));
        var result = api.execute(new ExpireOrderByPaymentReq(1L, deadline));
        assertEquals(1L, result.orderId());
        assertEquals(PaymentOrderStatus.EXPIRED, result.status());
        assertEquals(OrderStatus.EXPIRED, order.getStatus());
    }

    @Test
    @DisplayName("존재하지 않는 주문과 잘못된 요청을 거부한다")
    void rejectsMissingAndInvalidOrders() {
        // given
        var repository = mock(OrderRepository.class);
        var api = new GetPaymentOrderApiImpl(repository);
        // when & then
        assertThrows(IllegalArgumentException.class, () -> api.execute(new GetPaymentOrderReq(0L)));
        assertThrows(BusinessException.class, () -> api.execute(new GetPaymentOrderReq(1L)));
    }
    @Test
    @DisplayName("준비 상태 외 주문도 현재 상태와 금액으로 조회한다")
    void getsNonReadyOrders() {
        // given
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        for (var status : List.of(PaymentOrderStatus.PAID, PaymentOrderStatus.CANCELLED, PaymentOrderStatus.EXPIRED)) {
            var repository = mock(OrderRepository.class);
            var order = Order.of(UUID.randomUUID(), 10L, List.of(OrderItem.of(1L, "상품", "옵션", 10000, 2)), now, now.plusMinutes(10));
            switch (status) {
                case PAID -> order.pay();
                case CANCELLED -> order.cancel();
                case EXPIRED -> order.expire(now.plusMinutes(10));
                default -> throw new AssertionError(status);
            }
            when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
            // when
            var result = new GetPaymentOrderApiImpl(repository).execute(new GetPaymentOrderReq(1L));
            // then
            assertEquals(status, result.status());
            assertEquals(20000, result.totalAmount());
        }
    }

    @Test
    @DisplayName("변경 API는 잘못된 요청과 존재하지 않는 주문을 거부한다")
    void changesRejectInvalidAndMissingOrders() {
        // given
        var repository = mock(OrderRepository.class);
        var paid = new MarkOrderPaidApiImpl(repository);
        var cancel = new CancelOrderByPaymentApiImpl(repository);
        var expire = new ExpireOrderByPaymentApiImpl(repository);
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        // when & then
        assertThrows(IllegalArgumentException.class, () -> paid.execute(null));
        assertThrows(IllegalArgumentException.class, () -> paid.execute(new MarkOrderPaidReq(0L)));
        assertThrows(IllegalArgumentException.class, () -> cancel.execute(null));
        assertThrows(IllegalArgumentException.class, () -> cancel.execute(new CancelOrderByPaymentReq(0L)));
        assertThrows(IllegalArgumentException.class, () -> expire.execute(null));
        assertThrows(IllegalArgumentException.class, () -> expire.execute(new ExpireOrderByPaymentReq(0L, now)));
        assertThrows(IllegalArgumentException.class, () -> expire.execute(new ExpireOrderByPaymentReq(1L, null)));
        assertEquals(com.ecommerce.project.order.internal.exception.OrderException.ORDER_NOT_FOUND, assertThrows(BusinessException.class, () -> paid.execute(new MarkOrderPaidReq(1L))).getErrorCode());
        assertEquals(com.ecommerce.project.order.internal.exception.OrderException.ORDER_NOT_FOUND, assertThrows(BusinessException.class, () -> cancel.execute(new CancelOrderByPaymentReq(1L))).getErrorCode());
        assertEquals(com.ecommerce.project.order.internal.exception.OrderException.ORDER_NOT_FOUND, assertThrows(BusinessException.class, () -> expire.execute(new ExpireOrderByPaymentReq(1L, now))).getErrorCode());
    }

    @Test
    @DisplayName("준비 상태가 아닌 주문의 취소와 만료는 거부하고 상태를 유지한다")
    void nonReadyOrdersRejectCancellationAndExpiration() {
        // given
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        for (var status : List.of(PaymentOrderStatus.PAID, PaymentOrderStatus.CANCELLED, PaymentOrderStatus.EXPIRED)) {
            var repository = mock(OrderRepository.class);
            var order = Order.of(UUID.randomUUID(), 10L, List.of(OrderItem.of(1L, "상품", "옵션", 10000, 1)), now, now.plusMinutes(10));
            switch (status) {
                case PAID -> order.pay();
                case CANCELLED -> order.cancel();
                case EXPIRED -> order.expire(now.plusMinutes(10));
                default -> throw new AssertionError(status);
            }
            when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
            // when & then
            assertEquals(com.ecommerce.project.order.internal.exception.OrderException.ORDER_STATE_CONFLICT, assertThrows(BusinessException.class, () -> new CancelOrderByPaymentApiImpl(repository).execute(new CancelOrderByPaymentReq(1L))).getErrorCode());
            assertEquals(com.ecommerce.project.order.internal.exception.OrderException.ORDER_STATE_CONFLICT, assertThrows(BusinessException.class, () -> new ExpireOrderByPaymentApiImpl(repository).execute(new ExpireOrderByPaymentReq(1L, now.plusMinutes(11)))).getErrorCode());
            assertEquals(status.name(), order.getStatus().name());
        }
    }

    @Test
    @DisplayName("취소 또는 만료된 주문은 결제 완료를 거부하고 상태를 유지한다")
    void terminatedOrdersRejectPayment() {
        // given
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        for (var status : List.of(OrderStatus.CANCELLED, OrderStatus.EXPIRED)) {
            var repository = mock(OrderRepository.class);
            var order = Order.of(UUID.randomUUID(), 10L, List.of(OrderItem.of(1L, "상품", "옵션", 10000, 1)), now, now.plusMinutes(10));
            if (status == OrderStatus.CANCELLED) order.cancel();
            else order.expire(now.plusMinutes(10));
            when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
            // when & then
            var exception = assertThrows(BusinessException.class, () -> new MarkOrderPaidApiImpl(repository).execute(new MarkOrderPaidReq(1L)));
            assertEquals(com.ecommerce.project.order.internal.exception.OrderException.ORDER_STATE_CONFLICT, exception.getErrorCode());
            assertEquals(status, order.getStatus());
        }
    }

    @Test
    @DisplayName("주문은 기한 직후에도 만료할 수 있다")
    void expiresAfterDeadline() {
        // given
        var repository = mock(OrderRepository.class);
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        var order = Order.of(UUID.randomUUID(), 10L, List.of(OrderItem.of(1L, "상품", "옵션", 10000, 1)), now, now.plusMinutes(10));
        when(repository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        // when
        var result = new ExpireOrderByPaymentApiImpl(repository).execute(new ExpireOrderByPaymentReq(1L, now.plusMinutes(10).plusNanos(1)));
        // then
        assertEquals(PaymentOrderStatus.EXPIRED, result.status());
    }
}
