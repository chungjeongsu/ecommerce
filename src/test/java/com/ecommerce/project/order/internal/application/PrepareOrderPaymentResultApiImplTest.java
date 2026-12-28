package com.ecommerce.project.order.internal.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.order.api.request.PrepareOrderPaymentResultReq;
import com.ecommerce.project.order.api.response.PrepareOrderPaymentResultRes.Status;
import com.ecommerce.project.order.internal.domain.Order;
import com.ecommerce.project.order.internal.domain.OrderItem;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class PrepareOrderPaymentResultApiImplTest {
    private final OrderRepository repository = mock(OrderRepository.class);
    private final PrepareOrderPaymentResultApiImpl api = new PrepareOrderPaymentResultApiImpl(repository);

    @Test @DisplayName("모든 주문 상태와 주문 식별자 및 총액을 반환한다")
    void returnsAllStates() {
        // given
        var expiry = LocalDateTime.of(2020, 1, 1, 0, 0);
        for (var status : Status.values()) {
            var order = Order.of(UUID.randomUUID(), 1L, List.of(OrderItem.of(2L, "테스트상품", null, 1250, 2)), expiry.minusHours(1), expiry);
            ReflectionTestUtils.setField(order, "id", 42L);
            switch (status) {
                case PAID -> order.pay();
                case CANCELLED -> order.cancel();
                case EXPIRED -> order.expire(expiry);
                case READY -> { }
            }
            when(repository.findLockedById(42L)).thenReturn(Optional.of(order));
            // when
            var result = api.execute(new PrepareOrderPaymentResultReq(42L));
            // then
            assertThat(result.orderId()).isEqualTo(42L);
            assertThat(result.totalAmount()).isEqualTo(2500);
            assertThat(result.status()).isEqualTo(status);
        }
    }

    @Test @DisplayName("존재하지 않는 주문은 업무 예외를 반환한다")
    void missing() {
        // given
        when(repository.findLockedById(42L)).thenReturn(Optional.empty());
        // when & then
        assertThatThrownBy(() -> api.execute(new PrepareOrderPaymentResultReq(42L))).isInstanceOf(BusinessException.class);
    }
}
