package com.ecommerce.project.order.internal.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.ReleaseInventoryReservationApi;
import com.ecommerce.project.order.internal.application.command.CancelOrderCommand;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import com.ecommerce.project.payment.api.PrepareOrderTerminationApi;
import com.ecommerce.project.user.api.AuthorizeBuyerApi;
import com.ecommerce.project.user.api.response.AuthorizeBuyerRes;
import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CancelOrderUseCaseImplTest {
    @Test @DisplayName("구매 권한이 없으면 주문을 조회하지 않는다")
    void rejectsUnauthorizedBuyer() {
        // given
        var repository = mock(OrderRepository.class);
        var users = mock(AuthorizeBuyerApi.class);
        var payment = mock(PrepareOrderTerminationApi.class);
        var inventory = mock(ReleaseInventoryReservationApi.class);
        when(users.execute(any())).thenReturn(new AuthorizeBuyerRes(false));
        var useCase = new CancelOrderUseCaseImpl(repository, users, payment, inventory, Clock.systemUTC());
        // when & then
        assertThatThrownBy(() -> useCase.execute(new CancelOrderCommand(1L, UUID.randomUUID()))).isInstanceOf(BusinessException.class);
        verifyNoInteractions(repository, payment, inventory);
    }

    @Test @DisplayName("결제 종료가 허용되면 잠긴 주문의 만료 시각을 전달하고 예약을 해제한다")
    void cancelsAfterPaymentPreparation() {
        // given
        var repository = mock(OrderRepository.class);
        var users = mock(AuthorizeBuyerApi.class);
        var payment = mock(PrepareOrderTerminationApi.class);
        var inventory = mock(ReleaseInventoryReservationApi.class);
        var order = mock(com.ecommerce.project.order.internal.domain.Order.class);
        var code = UUID.randomUUID();
        var expiry = java.time.LocalDateTime.of(2026, 1, 1, 1, 0);
        when(users.execute(any())).thenReturn(new AuthorizeBuyerRes(true));
        when(repository.findByOrderCode(code)).thenReturn(java.util.Optional.of(order));
        when(order.getBuyerId()).thenReturn(1L);
        when(order.getId()).thenReturn(42L);
        when(order.getOrderCode()).thenReturn(code);
        when(order.getExpiresAt()).thenReturn(expiry);
        when(order.getStatus()).thenReturn(com.ecommerce.project.order.internal.domain.OrderStatus.READY, com.ecommerce.project.order.internal.domain.OrderStatus.CANCELLED);
        when(payment.prepare(any())).thenReturn(new com.ecommerce.project.payment.api.response.PrepareOrderTerminationRes(true, null));
        var useCase = new CancelOrderUseCaseImpl(repository, users, payment, inventory, fixedClock());
        // when
        var result = useCase.execute(new CancelOrderCommand(1L, code));
        // then
        org.assertj.core.api.Assertions.assertThat(result.status()).isEqualTo(com.ecommerce.project.order.internal.domain.OrderStatus.CANCELLED);
        var request = org.mockito.ArgumentCaptor.forClass(com.ecommerce.project.payment.api.request.PrepareOrderTerminationReq.class);
        var sequence = inOrder(repository, payment, order, inventory);
        sequence.verify(repository).findByOrderCode(code);
        sequence.verify(payment).prepare(request.capture());
        sequence.verify(order).cancel();
        sequence.verify(inventory).execute(new com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq(42L));
        org.assertj.core.api.Assertions.assertThat(request.getValue().orderExpiresAt()).isEqualTo(expiry);
        org.assertj.core.api.Assertions.assertThat(request.getValue().currentTime()).isEqualTo(java.time.LocalDateTime.of(2026, 1, 1, 0, 0));
        org.assertj.core.api.Assertions.assertThat(request.getValue().orderId()).isEqualTo(42L);
        org.assertj.core.api.Assertions.assertThat(request.getValue().purpose()).isEqualTo(com.ecommerce.project.payment.api.request.PrepareOrderTerminationReq.Purpose.CANCEL);
    }

    @Test @DisplayName("소유자가 다르면 403으로 거절한다")
    void rejectsOtherOwner() {
        // given
        var repository = mock(OrderRepository.class); var users = mock(AuthorizeBuyerApi.class);
        var payment = mock(PrepareOrderTerminationApi.class); var inventory = mock(ReleaseInventoryReservationApi.class);
        var code = UUID.randomUUID(); var order = realOrder(code);
        when(users.execute(any())).thenReturn(new AuthorizeBuyerRes(true));
        when(repository.findByOrderCode(code)).thenReturn(java.util.Optional.of(order));
        var useCase = new CancelOrderUseCaseImpl(repository, users, payment, inventory, fixedClock());
        // when & then
        assertThatThrownBy(() -> useCase.execute(new CancelOrderCommand(2L, code)))
            .isInstanceOfSatisfying(BusinessException.class, e -> org.assertj.core.api.Assertions.assertThat(e.getErrorCode().getStatus().value()).isEqualTo(403));
        verifyNoInteractions(payment, inventory);
    }

    @Test @DisplayName("주문이 없으면 404로 거절한다")
    void rejectsMissingOrder() {
        // given
        var repository = mock(OrderRepository.class); var users = mock(AuthorizeBuyerApi.class);
        var payment = mock(PrepareOrderTerminationApi.class); var inventory = mock(ReleaseInventoryReservationApi.class);
        when(users.execute(any())).thenReturn(new AuthorizeBuyerRes(true));
        var useCase = new CancelOrderUseCaseImpl(repository, users, payment, inventory, fixedClock());
        // when & then
        assertThatThrownBy(() -> useCase.execute(new CancelOrderCommand(1L, UUID.randomUUID())))
            .isInstanceOfSatisfying(BusinessException.class, e -> org.assertj.core.api.Assertions.assertThat(e.getErrorCode().getStatus().value()).isEqualTo(404));
        verifyNoInteractions(payment, inventory);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = com.ecommerce.project.order.internal.domain.OrderStatus.class, names = {"PAID", "CANCELLED", "EXPIRED"})
    @DisplayName("종료된 주문은 409로 거절한다")
    void rejectsNonReady(com.ecommerce.project.order.internal.domain.OrderStatus status) {
        // given
        var repository = mock(OrderRepository.class); var users = mock(AuthorizeBuyerApi.class);
        var payment = mock(PrepareOrderTerminationApi.class); var inventory = mock(ReleaseInventoryReservationApi.class);
        var code = UUID.randomUUID(); var order = realOrder(code);
        switch (status) { case PAID -> order.pay(); case CANCELLED -> order.cancel(); case EXPIRED -> order.expire(order.getExpiresAt()); default -> throw new AssertionError(); }
        when(users.execute(any())).thenReturn(new AuthorizeBuyerRes(true));
        when(repository.findByOrderCode(code)).thenReturn(java.util.Optional.of(order));
        var useCase = new CancelOrderUseCaseImpl(repository, users, payment, inventory, fixedClock());
        // when & then
        assertThatThrownBy(() -> useCase.execute(new CancelOrderCommand(1L, code)))
            .isInstanceOfSatisfying(BusinessException.class, e -> org.assertj.core.api.Assertions.assertThat(e.getErrorCode().getStatus().value()).isEqualTo(409));
        verifyNoInteractions(payment, inventory);
        org.assertj.core.api.Assertions.assertThat(order.getStatus()).isEqualTo(status);
    }

    @Test @DisplayName("결제 종료가 거절되면 주문과 재고를 변경하지 않는다")
    void rejectsBlockedPayment() {
        // given
        var repository = mock(OrderRepository.class); var users = mock(AuthorizeBuyerApi.class);
        var payment = mock(PrepareOrderTerminationApi.class); var inventory = mock(ReleaseInventoryReservationApi.class);
        var code = UUID.randomUUID(); var order = spy(realOrder(code));
        org.springframework.test.util.ReflectionTestUtils.setField(order, "id", 42L);
        when(users.execute(any())).thenReturn(new AuthorizeBuyerRes(true));
        when(repository.findByOrderCode(code)).thenReturn(java.util.Optional.of(order));
        when(payment.prepare(any())).thenReturn(new com.ecommerce.project.payment.api.response.PrepareOrderTerminationRes(false, com.ecommerce.project.payment.api.response.PrepareOrderTerminationRes.BlockingReason.PG_RESULT_REQUIRED));
        var useCase = new CancelOrderUseCaseImpl(repository, users, payment, inventory, fixedClock());
        // when & then
        assertThatThrownBy(() -> useCase.execute(new CancelOrderCommand(1L, code)))
            .isInstanceOfSatisfying(BusinessException.class, e -> org.assertj.core.api.Assertions.assertThat(e.getErrorCode().getStatus().value()).isEqualTo(409));
        verify(order, never()).cancel(); verifyNoInteractions(inventory);
    }

    @Test @DisplayName("재고 해제 예외를 전파한다")
    void propagatesInventoryFailure() {
        // given
        var repository = mock(OrderRepository.class); var users = mock(AuthorizeBuyerApi.class);
        var payment = mock(PrepareOrderTerminationApi.class); var inventory = mock(ReleaseInventoryReservationApi.class);
        var code = UUID.randomUUID(); var order = realOrder(code);
        org.springframework.test.util.ReflectionTestUtils.setField(order, "id", 42L);
        when(users.execute(any())).thenReturn(new AuthorizeBuyerRes(true));
        when(repository.findByOrderCode(code)).thenReturn(java.util.Optional.of(order));
        when(payment.prepare(any())).thenReturn(new com.ecommerce.project.payment.api.response.PrepareOrderTerminationRes(true, null));
        var failure = new IllegalStateException("inventory"); doThrow(failure).when(inventory).execute(any());
        var useCase = new CancelOrderUseCaseImpl(repository, users, payment, inventory, fixedClock());
        // when & then
        assertThatThrownBy(() -> useCase.execute(new CancelOrderCommand(1L, code))).isSameAs(failure);
    }

    private static Clock fixedClock() { return Clock.fixed(java.time.Instant.parse("2026-01-01T00:00:00Z"), java.time.ZoneOffset.UTC); }
    private static com.ecommerce.project.order.internal.domain.Order realOrder(UUID code) {
        var now = java.time.LocalDateTime.of(2026, 1, 1, 0, 0);
        return com.ecommerce.project.order.internal.domain.Order.of(code, 1L, java.util.List.of(com.ecommerce.project.order.internal.domain.OrderItem.of(1L, "상품", "", 100L, 1)), now, now.plusHours(1));
    }
}
