package com.ecommerce.project.order.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import com.ecommerce.project.inventory.api.ReleaseInventoryReservationApi;
import com.ecommerce.project.order.internal.application.command.ExpireOrderCommand;
import com.ecommerce.project.order.internal.domain.Order;
import com.ecommerce.project.order.internal.domain.OrderStatus;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import com.ecommerce.project.payment.api.PrepareOrderTerminationApi;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ExpireOrderUseCaseImplTest {
    @Test @DisplayName("기한 전 주문은 결제와 재고를 변경하지 않는다")
    void skipsBeforeExpiry() {
        // given
        var repository = mock(OrderRepository.class);
        var payment = mock(PrepareOrderTerminationApi.class);
        var inventory = mock(ReleaseInventoryReservationApi.class);
        var order = mock(Order.class);
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        when(repository.findLockedById(1L)).thenReturn(Optional.of(order));
        when(order.getStatus()).thenReturn(OrderStatus.ACCEPTED);
        when(order.getExpiresAt()).thenReturn(now.plusSeconds(1));
        var useCase = new ExpireOrderUseCaseImpl(repository, payment, inventory);
        // when
        var result = useCase.execute(new ExpireOrderCommand(1L, now));
        // then
        assertThat(result.skipped()).isTrue();
        verifyNoInteractions(payment, inventory);
    }
    @Test @DisplayName("없는 주문은 오류를 반환하고 다른 협력 객체를 호출하지 않는다")
    void missingOrder() {
        // given
        var repository = mock(OrderRepository.class);
        var payment = mock(PrepareOrderTerminationApi.class);
        var inventory = mock(ReleaseInventoryReservationApi.class);
        var useCase = new ExpireOrderUseCaseImpl(repository, payment, inventory);
        // when & then
        org.junit.jupiter.api.Assertions.assertThrows(com.ecommerce.project.global.exception.BusinessException.class,
                () -> useCase.execute(new ExpireOrderCommand(1L, LocalDateTime.of(2026, 1, 1, 0, 0))));
        verifyNoInteractions(payment, inventory);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = OrderStatus.class, names = {"CANCELLED", "EXPIRED"})
    @DisplayName("준비 상태가 아닌 주문은 건너뛴다")
    void skipsNonReady(OrderStatus status) {
        // given
        var repository = mock(OrderRepository.class);
        var payment = mock(PrepareOrderTerminationApi.class);
        var inventory = mock(ReleaseInventoryReservationApi.class);
        var order = mock(Order.class);
        when(repository.findLockedById(1L)).thenReturn(Optional.of(order));
        when(order.getStatus()).thenReturn(status);
        // when
        var result = new ExpireOrderUseCaseImpl(repository, payment, inventory).execute(new ExpireOrderCommand(1L, LocalDateTime.of(2026, 1, 1, 0, 0)));
        // then
        assertThat(result.skipped()).isTrue();
        verify(order, never()).expire(any());
        verifyNoInteractions(payment, inventory);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {0, 1})
    @DisplayName("기한 정각과 이후에는 잠금 결제 준비 주문 만료 재고 해제 순으로 처리한다")
    void expiresAtOrAfterDeadline(int seconds) {
        // given
        var repository = mock(OrderRepository.class);
        var payment = mock(PrepareOrderTerminationApi.class);
        var inventory = mock(ReleaseInventoryReservationApi.class);
        var order = mock(Order.class);
        var deadline = LocalDateTime.of(2026, 1, 1, 0, 0);
        var now = deadline.plusSeconds(seconds);
        when(repository.findLockedById(1L)).thenReturn(Optional.of(order));
        when(order.getStatus()).thenReturn(OrderStatus.ACCEPTED);
        when(order.getExpiresAt()).thenReturn(deadline);
        when(order.getId()).thenReturn(1L);
        when(payment.prepare(any())).thenReturn(new com.ecommerce.project.payment.api.response.PrepareOrderTerminationRes(true, null));
        // when
        var result = new ExpireOrderUseCaseImpl(repository, payment, inventory).execute(new ExpireOrderCommand(1L, now));
        // then
        assertThat(result.skipped()).isFalse();
        var sequence = inOrder(repository, payment, order, inventory);
        sequence.verify(repository).findLockedById(1L);
        sequence.verify(payment).prepare(new com.ecommerce.project.payment.api.request.PrepareOrderTerminationReq(1L, com.ecommerce.project.payment.api.request.PrepareOrderTerminationReq.Purpose.EXPIRE, now, deadline));
        sequence.verify(order).expire(now);
        sequence.verify(inventory).execute(new com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq(1L));
    }

    @Test @DisplayName("결제 종료가 거절되면 주문과 재고를 변경하지 않는다")
    void skipsBlockedPayment() {
        // given
        var repository = mock(OrderRepository.class);
        var payment = mock(PrepareOrderTerminationApi.class);
        var inventory = mock(ReleaseInventoryReservationApi.class);
        var order = mock(Order.class);
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        when(repository.findLockedById(1L)).thenReturn(Optional.of(order));
        when(order.getStatus()).thenReturn(OrderStatus.ACCEPTED);
        when(order.getExpiresAt()).thenReturn(now);
        when(order.getId()).thenReturn(1L);
        when(payment.prepare(any())).thenReturn(new com.ecommerce.project.payment.api.response.PrepareOrderTerminationRes(false, com.ecommerce.project.payment.api.response.PrepareOrderTerminationRes.BlockingReason.PG_RESULT_REQUIRED));
        // when
        var result = new ExpireOrderUseCaseImpl(repository, payment, inventory).execute(new ExpireOrderCommand(1L, now));
        // then
        assertThat(result.skipped()).isTrue();
        verify(order, never()).expire(any());
        verifyNoInteractions(inventory);
    }

    @Test @DisplayName("재고 해제 실패를 호출자에게 전파한다")
    void propagatesReleaseFailure() {
        // given
        var repository = mock(OrderRepository.class);
        var payment = mock(PrepareOrderTerminationApi.class);
        var inventory = mock(ReleaseInventoryReservationApi.class);
        var order = mock(Order.class);
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        when(repository.findLockedById(1L)).thenReturn(Optional.of(order));
        when(order.getStatus()).thenReturn(OrderStatus.ACCEPTED);
        when(order.getExpiresAt()).thenReturn(now);
        when(order.getId()).thenReturn(1L);
        when(payment.prepare(any())).thenReturn(new com.ecommerce.project.payment.api.response.PrepareOrderTerminationRes(true, null));
        var failure = new IllegalStateException("release failed");
        when(inventory.execute(any())).thenThrow(failure);
        // when & then
        assertThat(org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> new ExpireOrderUseCaseImpl(repository, payment, inventory).execute(new ExpireOrderCommand(1L, now)))).isSameAs(failure);
        verify(order).expire(now);
    }
}
