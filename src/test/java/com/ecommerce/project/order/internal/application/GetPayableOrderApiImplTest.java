package com.ecommerce.project.order.internal.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.order.api.request.GetPayableOrderReq;
import com.ecommerce.project.order.internal.domain.*;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import com.ecommerce.project.user.api.AuthorizeBuyerApi;
import com.ecommerce.project.user.api.response.AuthorizeBuyerRes;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.springframework.test.util.ReflectionTestUtils;

class GetPayableOrderApiImplTest {
    com.ecommerce.project.inventory.api.GetOrderReservationStatusApi reservations = org.mockito.Mockito.mock(com.ecommerce.project.inventory.api.GetOrderReservationStatusApi.class, invocation -> new com.ecommerce.project.inventory.api.response.GetOrderReservationStatusRes(true));

    OrderRepository repository = mock(OrderRepository.class);
    AuthorizeBuyerApi users = mock(AuthorizeBuyerApi.class);
    LocalDateTime expiry = LocalDateTime.of(2026, 1, 1, 12, 0);
    UUID code = UUID.randomUUID();
    Order order = Order.of(code, 1L, List.of(OrderItem.of(2L, "상품", null, 1250, 2)), expiry.minusHours(1), expiry);
    GetPayableOrderReq request = new GetPayableOrderReq(1L, code);
    GetPayableOrderApiImpl api(LocalDateTime now) { return new GetPayableOrderApiImpl(repository, users, Clock.fixed(now.toInstant(ZoneOffset.UTC), ZoneOffset.UTC), reservations); }
    @BeforeEach void setup() { ReflectionTestUtils.setField(order, "id", 42L); ReflectionTestUtils.setField(order.getItems().get(0), "id", 1L); when(users.execute(any())).thenReturn(new AuthorizeBuyerRes(true)); when(repository.findByOrderCode(code)).thenReturn(Optional.of(order)); }
    @Test @DisplayName("기한 직전 주문의 공개 값이 정확하다") void success() {
        // given
        var api = api(expiry.minusNanos(1));
        // when
        var result = api.execute(request);
        // then
        assertThat(result.orderId()).isEqualTo(42L); assertThat(result.orderCode()).isEqualTo(code); assertThat(result.totalAmount()).isEqualTo(2500); assertThat(result.expiresAt()).isEqualTo(expiry); assertThat(result.reservationCompleted()).isTrue();
    }
    @Test @DisplayName("존재하지 않는 주문은 거절한다") void missing() {
        // given
        when(repository.findByOrderCode(code)).thenReturn(Optional.empty());
        // when & then
        assertThatThrownBy(() -> api(expiry.minusSeconds(1)).execute(request)).isInstanceOf(BusinessException.class);
    }
    @Test @DisplayName("다른 구매자의 주문은 거절한다") void owner() {
        // given
        var other = new GetPayableOrderReq(3L, code);
        // when & then
        assertThatThrownBy(() -> api(expiry.minusSeconds(1)).execute(other)).isInstanceOf(BusinessException.class);
    }
    @Test @DisplayName("구매 권한이 없으면 거절한다") void unauthorized() {
        // given
        when(users.execute(any())).thenReturn(new AuthorizeBuyerRes(false));
        // when & then
        assertThatThrownBy(() -> api(expiry.minusSeconds(1)).execute(request)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(repository);
    }
    @Test @DisplayName("기한 정각과 이후에는 거절한다") void expired() {
        // given
        var times = List.of(expiry, expiry.plusNanos(1));
        // when & then
        times.forEach(time -> assertThatThrownBy(() -> api(time).execute(request)).isInstanceOf(BusinessException.class));
    }
    @Test @DisplayName("종료된 모든 주문 상태는 거절한다") void terminal() {
        // given
        for (int i = 0; i < 2; i++) {
            Order terminal = Order.of(code, 1L, List.of(OrderItem.of(2L, "상품", null, 1, 1)), expiry.minusHours(1), expiry);
            if (i == 0) terminal.cancel(); else terminal.expire(expiry);
            when(repository.findByOrderCode(code)).thenReturn(Optional.of(terminal));
            // when & then
            assertThatThrownBy(() -> api(expiry.minusSeconds(1)).execute(request)).isInstanceOf(BusinessException.class);
        }
    }
}
