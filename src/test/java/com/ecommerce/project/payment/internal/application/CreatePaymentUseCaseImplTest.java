package com.ecommerce.project.payment.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.order.api.GetPaymentOrderApi;
import com.ecommerce.project.order.api.response.GetPaymentOrderRes;
import com.ecommerce.project.order.api.response.PaymentOrderStatus;
import com.ecommerce.project.payment.internal.application.command.CreatePaymentCommand;
import com.ecommerce.project.payment.internal.domain.Payment;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import com.ecommerce.project.user.api.AuthorizeBuyerApi;
import com.ecommerce.project.user.api.response.AuthorizeBuyerRes;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CreatePaymentUseCaseImplTest {
    com.ecommerce.project.inventory.api.GetOrderReservationStatusApi reservations = org.mockito.Mockito.mock(com.ecommerce.project.inventory.api.GetOrderReservationStatusApi.class, invocation -> new com.ecommerce.project.inventory.api.response.GetOrderReservationStatusRes(true));

    @Test
    @DisplayName("준비된 본인 주문에 결제를 생성한다")
    void createsPayment() {
        // given
        var buyers = mock(AuthorizeBuyerApi.class);
        var orders = mock(GetPaymentOrderApi.class);
        var payments = mock(PaymentRepository.class);
        var clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        var expiry = LocalDateTime.of(2026, 1, 1, 1, 0);
        when(buyers.execute(any())).thenReturn(new AuthorizeBuyerRes(true));
        when(orders.execute(any())).thenReturn(new GetPaymentOrderRes(2L, 1L, 100L, expiry, PaymentOrderStatus.ACCEPTED, java.util.List.of(new GetPaymentOrderRes.Item(1L, 2L, 1))));
        when(payments.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var useCase = new CreatePaymentUseCaseImpl(buyers, orders, payments, clock, reservations);
        // when
        var result = useCase.execute(new CreatePaymentCommand(1L, 2L, 100L));
        // then
        var sequence = inOrder(orders, payments, reservations);
        sequence.verify(orders).execute(any());
        sequence.verify(payments).findByOrderIdOrderByIdAsc(2L);
        sequence.verify(payments).saveAndFlush(any());
        sequence.verify(reservations).execute(new com.ecommerce.project.inventory.api.request.GetOrderReservationStatusReq(2L,
                java.util.List.of(new com.ecommerce.project.inventory.api.request.GetOrderReservationStatusReq.Item(1L, 2L, 1))));
        assertThat(result.amount()).isEqualTo(100L);
        assertThat(result.expiresAt()).isEqualTo(expiry);
        assertThat(result.pgOrderId()).isNotBlank();
    }

    @Test
    @DisplayName("주문 금액이 다르면 결제를 저장하지 않는다")
    void rejectsWrongAmount() {
        // given
        var buyers = mock(AuthorizeBuyerApi.class);
        var orders = mock(GetPaymentOrderApi.class);
        var payments = mock(PaymentRepository.class);
        var clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        when(buyers.execute(any())).thenReturn(new AuthorizeBuyerRes(true));
        when(orders.execute(any())).thenReturn(new GetPaymentOrderRes(2L, 1L, 100L, LocalDateTime.of(2026, 1, 1, 1, 0), PaymentOrderStatus.ACCEPTED, java.util.List.of(new GetPaymentOrderRes.Item(1L, 2L, 1))));
        var useCase = new CreatePaymentUseCaseImpl(buyers, orders, payments, clock, reservations);
        // when & then
        assertThatThrownBy(() -> useCase.execute(new CreatePaymentCommand(1L, 2L, 99L))).isInstanceOf(BusinessException.class);
        verify(payments, never()).saveAndFlush(any());
    }
    @Test
    @DisplayName("기한이 현재 시각과 같으면 결제를 생성하지 않는다")
    void rejectsExpiredOrder() {
        // given
        var buyers = mock(AuthorizeBuyerApi.class);
        var orders = mock(GetPaymentOrderApi.class);
        var payments = mock(PaymentRepository.class);
        var clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        when(buyers.execute(any())).thenReturn(new AuthorizeBuyerRes(true));
        when(orders.execute(any())).thenReturn(new GetPaymentOrderRes(2L, 1L, 100L, LocalDateTime.of(2026, 1, 1, 0, 0), PaymentOrderStatus.ACCEPTED, java.util.List.of(new GetPaymentOrderRes.Item(1L, 2L, 1))));
        var useCase = new CreatePaymentUseCaseImpl(buyers, orders, payments, clock, reservations);
        // when & then
        assertThatThrownBy(() -> useCase.execute(new CreatePaymentCommand(1L, 2L, 100L))).isInstanceOf(BusinessException.class);
        verify(payments, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("구매자 권한이 없으면 주문을 조회하지 않는다")
    void rejectsUnauthorizedBuyer() {
        // given
        var buyers = mock(AuthorizeBuyerApi.class);
        var orders = mock(GetPaymentOrderApi.class);
        var payments = mock(PaymentRepository.class);
        when(buyers.execute(any())).thenReturn(new AuthorizeBuyerRes(false));
        var useCase = new CreatePaymentUseCaseImpl(buyers, orders, payments, Clock.systemUTC(), reservations);
        // when & then
        assertThatThrownBy(() -> useCase.execute(new CreatePaymentCommand(1L, 2L, 100L))).isInstanceOf(BusinessException.class);
        verifyNoInteractions(orders, payments);
    }
    @Test
    @DisplayName("타인의 주문과 준비 상태가 아닌 주문은 거부한다")
    void rejectsWrongOwnerAndNonReadyOrders() {
        // given
        var buyers = mock(AuthorizeBuyerApi.class);
        var orders = mock(GetPaymentOrderApi.class);
        var payments = mock(PaymentRepository.class);
        var clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        when(buyers.execute(any())).thenReturn(new AuthorizeBuyerRes(true));
        var useCase = new CreatePaymentUseCaseImpl(buyers, orders, payments, clock, reservations);
        var expiry = LocalDateTime.of(2026, 1, 1, 1, 0);
        // when & then
        when(orders.execute(any())).thenReturn(new GetPaymentOrderRes(2L, 3L, 100L, expiry, PaymentOrderStatus.ACCEPTED, java.util.List.of(new GetPaymentOrderRes.Item(1L, 2L, 1))));
        assertThatThrownBy(() -> useCase.execute(new CreatePaymentCommand(1L, 2L, 100L))).isInstanceOf(BusinessException.class);
        for (var status : PaymentOrderStatus.values()) {
            if (status == PaymentOrderStatus.ACCEPTED) continue;
            when(orders.execute(any())).thenReturn(new GetPaymentOrderRes(2L, 1L, 100L, expiry, status, java.util.List.of(new GetPaymentOrderRes.Item(1L, 2L, 1))));
            assertThatThrownBy(() -> useCase.execute(new CreatePaymentCommand(1L, 2L, 100L))).isInstanceOf(BusinessException.class);
        }
        verify(payments, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("과거 기한과 완료 결제 이력이 있는 주문은 거부한다")
    void rejectsPastExpiryAndDoneHistory() {
        // given
        var buyers = mock(AuthorizeBuyerApi.class);
        var orders = mock(GetPaymentOrderApi.class);
        var payments = mock(PaymentRepository.class);
        var clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        when(buyers.execute(any())).thenReturn(new AuthorizeBuyerRes(true));
        var useCase = new CreatePaymentUseCaseImpl(buyers, orders, payments, clock, reservations);
        when(orders.execute(any())).thenReturn(new GetPaymentOrderRes(2L, 1L, 100L, LocalDateTime.of(2025, 12, 31, 23, 59), PaymentOrderStatus.ACCEPTED, java.util.List.of(new GetPaymentOrderRes.Item(1L, 2L, 1))));
        // when & then
        assertThatThrownBy(() -> useCase.execute(new CreatePaymentCommand(1L, 2L, 100L))).isInstanceOf(BusinessException.class);
        when(orders.execute(any())).thenReturn(new GetPaymentOrderRes(2L, 1L, 100L, LocalDateTime.of(2026, 1, 1, 1, 0), PaymentOrderStatus.ACCEPTED, java.util.List.of(new GetPaymentOrderRes.Item(1L, 2L, 1))));
        var done = Payment.of(2L, 100L, "done", "idem", LocalDateTime.now(clock), LocalDateTime.now(clock).plusHours(1));
        done.startApproval("key"); done.complete();
        when(payments.findByOrderIdOrderByIdAsc(2L)).thenReturn(java.util.List.of(done));
        assertThatThrownBy(() -> useCase.execute(new CreatePaymentCommand(1L, 2L, 100L))).isInstanceOf(BusinessException.class);
        verify(payments, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("0원 주문도 주문 기한과 UUID를 가진 결제로 생성한다")
    void createsZeroAmountPayment() {
        // given
        var buyers = mock(AuthorizeBuyerApi.class);
        var orders = mock(GetPaymentOrderApi.class);
        var payments = mock(PaymentRepository.class);
        var expiry = LocalDateTime.of(2026, 1, 1, 1, 0);
        when(buyers.execute(any())).thenReturn(new AuthorizeBuyerRes(true));
        when(orders.execute(any())).thenReturn(new GetPaymentOrderRes(2L, 1L, 0L, expiry, PaymentOrderStatus.ACCEPTED, java.util.List.of(new GetPaymentOrderRes.Item(1L, 2L, 1))));
        when(payments.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var useCase = new CreatePaymentUseCaseImpl(buyers, orders, payments, Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC), reservations);
        // when
        var result = useCase.execute(new CreatePaymentCommand(1L, 2L, 0L));
        // then
        assertThat(result.amount()).isZero();
        assertThat(result.expiresAt()).isEqualTo(expiry);
        assertThat(java.util.UUID.fromString(result.pgOrderId()).toString()).isEqualTo(result.pgOrderId());
    }
    @Test
    @DisplayName("존재하지 않는 주문의 예외를 전달하고 결제를 저장하지 않는다")
    void propagatesMissingOrder() {
        // given
        var buyers = mock(AuthorizeBuyerApi.class);
        var orders = mock(GetPaymentOrderApi.class);
        var payments = mock(PaymentRepository.class);
        var failure = new BusinessException(notFoundCode());
        when(buyers.execute(any())).thenReturn(new AuthorizeBuyerRes(true));
        when(orders.execute(any())).thenThrow(failure);
        var useCase = new CreatePaymentUseCaseImpl(buyers, orders, payments, Clock.systemUTC(), reservations);
        // when & then
        assertThatThrownBy(() -> useCase.execute(new CreatePaymentCommand(1L, 2L, 100L))).isSameAs(failure);
        verify(payments, never()).saveAndFlush(any());
    }
    private static com.ecommerce.project.global.exception.ErrorCode notFoundCode() {
        return new com.ecommerce.project.global.exception.ErrorCode() {
            public org.springframework.http.HttpStatus getStatus() { return org.springframework.http.HttpStatus.NOT_FOUND; }
            public String getMessage() { return "주문을 찾을 수 없습니다"; }
        };
    }
}
