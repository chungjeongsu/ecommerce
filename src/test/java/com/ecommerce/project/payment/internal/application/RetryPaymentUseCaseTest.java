package com.ecommerce.project.payment.internal.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.order.api.GetPaymentOrderApi;
import com.ecommerce.project.order.api.response.*;
import com.ecommerce.project.payment.internal.application.command.RetryPaymentCommand;
import com.ecommerce.project.payment.internal.domain.*;
import com.ecommerce.project.payment.internal.exception.PaymentException;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import com.ecommerce.project.user.api.AuthorizeBuyerApi;
import com.ecommerce.project.user.api.response.AuthorizeBuyerRes;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

class RetryPaymentUseCaseTest {
    com.ecommerce.project.inventory.api.GetOrderReservationStatusApi reservations = org.mockito.Mockito.mock(com.ecommerce.project.inventory.api.GetOrderReservationStatusApi.class, invocation -> new com.ecommerce.project.inventory.api.response.GetOrderReservationStatusRes(true));

    final AuthorizeBuyerApi buyers = mock(AuthorizeBuyerApi.class);
    final GetPaymentOrderApi orders = mock(GetPaymentOrderApi.class);
    final PaymentRepository payments = mock(PaymentRepository.class);
    final Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
    final LocalDateTime now = LocalDateTime.now(clock);
    final Payment original = Payment.of(2L, 100, "old-order", "old-idempotency", now.minusHours(2), now.minusHours(1));

    @BeforeEach
    void prepare() {
        ReflectionTestUtils.setField(original, "id", 3L);
        when(buyers.execute(any())).thenReturn(new AuthorizeBuyerRes(true));
        when(orders.execute(any())).thenReturn(new GetPaymentOrderRes(2L, 1L, 200, now.plusHours(1), PaymentOrderStatus.ACCEPTED, java.util.List.of(new GetPaymentOrderRes.Item(1L, 2L, 1))));
        when(payments.findOrderIdByPaymentId(3L)).thenReturn(Optional.of(2L));
        when(payments.findByOrderIdOrderByIdAsc(2L)).thenReturn(List.of(original));
        when(payments.saveAndFlush(any())).thenAnswer(call -> {
            Payment payment = call.getArgument(0);
            ReflectionTestUtils.setField(payment, "id", 4L);
            return payment;
        });
    }

    @ParameterizedTest
    @EnumSource(value = PaymentStatus.class, names = {"ABORTED", "EXPIRED"})
    @DisplayName("종료 결제 이력을 보존하고 주문 총액으로 새로운 준비 결제를 생성한다")
    void createsNewPayment(PaymentStatus status) {
        // given
        original.startApproval("old-key");
        if (status == PaymentStatus.ABORTED) original.abort(); else original.expireByPgConfirmation();
        var snapshot = new Object[]{original.getId(), original.getOrderId(), original.getAmount(), original.getStatus(), original.getPgOrderId(), original.getPgPaymentKey(), original.getPgApprovalIdempotencyKey(), original.getCreatedAt(), original.getExpiresAt(), original.getApprovalStartedAt()};
        // when
        var result = new RetryPaymentUseCaseImpl(buyers, orders, payments, clock, reservations).execute(new RetryPaymentCommand(1L, 3L));
        // then
        assertThat(result.paymentId()).isEqualTo(4L);
        assertThat(result.amount()).isEqualTo(200);
        var captor = org.mockito.ArgumentCaptor.forClass(Payment.class);
        verify(payments).saveAndFlush(captor.capture());
        var created = captor.getValue();
        assertThat(created.getStatus()).isEqualTo(PaymentStatus.READY);
        assertThat(created.getPgOrderId()).isNotEqualTo(original.getPgOrderId());
        assertThat(created.getPgApprovalIdempotencyKey()).isNotEqualTo(original.getPgApprovalIdempotencyKey());
        assertThat(created.getExpiresAt()).isEqualTo(now.plusHours(1));
        assertThat(new Object[]{original.getId(), original.getOrderId(), original.getAmount(), original.getStatus(), original.getPgOrderId(), original.getPgPaymentKey(), original.getPgApprovalIdempotencyKey(), original.getCreatedAt(), original.getExpiresAt(), original.getApprovalStartedAt()}).containsExactly(snapshot);
        var sequence = inOrder(orders, payments);
        sequence.verify(orders).execute(any());
        sequence.verify(payments).findByOrderIdOrderByIdAsc(2L);
    }

    @ParameterizedTest
    @EnumSource(value = PaymentStatus.class, names = {"READY", "IN_PROGRESS", "UNKNOWN", "DONE"})
    @DisplayName("종료되지 않았거나 성공한 원본 결제의 재시도를 거부한다")
    void rejectsOriginal(PaymentStatus status) {
        // given
        if (status != PaymentStatus.READY) original.startApproval("key");
        if (status == PaymentStatus.UNKNOWN) original.markUnknown();
        if (status == PaymentStatus.DONE) original.complete();
        // when & then
        assertThatThrownBy(() -> new RetryPaymentUseCaseImpl(buyers, orders, payments, clock, reservations).execute(new RetryPaymentCommand(1L, 3L)))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(PaymentException.CONFLICT);
        verify(payments, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @EnumSource(value = PaymentStatus.class, names = {"IN_PROGRESS", "UNKNOWN", "DONE"})
    @DisplayName("같은 주문에 승인 진행 또는 미확정 또는 성공 결제가 있으면 거부한다")
    void rejectsSibling(PaymentStatus status) {
        // given
        original.expire(now);
        var sibling = Payment.of(2L, 200, "sibling", "sibling-key", now, now.plusHours(1));
        sibling.startApproval("key");
        if (status == PaymentStatus.UNKNOWN) sibling.markUnknown();
        if (status == PaymentStatus.DONE) sibling.complete();
        when(payments.findByOrderIdOrderByIdAsc(2L)).thenReturn(List.of(original, sibling));
        // when & then
        assertThatThrownBy(() -> new RetryPaymentUseCaseImpl(buyers, orders, payments, clock, reservations).execute(new RetryPaymentCommand(1L, 3L))).isInstanceOf(BusinessException.class);
        verify(payments, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("종료 주문과 기한에 도달한 주문에는 새 결제를 생성하지 않는다")
    void rejectsOrder() {
        // given
        original.expire(now);
        // when & then
        for (var status : PaymentOrderStatus.values()) {
            when(orders.execute(any())).thenReturn(new GetPaymentOrderRes(2L, 1L, 200, status == PaymentOrderStatus.ACCEPTED ? now : now.plusHours(1), status, java.util.List.of(new GetPaymentOrderRes.Item(1L, 2L, 1))));
            assertThatThrownBy(() -> new RetryPaymentUseCaseImpl(buyers, orders, payments, clock, reservations).execute(new RetryPaymentCommand(1L, 3L))).isInstanceOf(BusinessException.class);
        }
        verify(payments, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("권한 없음과 다른 구매자의 주문 및 없는 결제를 거부한다")
    void rejectsUnauthorizedAndMissing() {
        // given
        var useCase = new RetryPaymentUseCaseImpl(buyers, orders, payments, clock, reservations);
        when(buyers.execute(any())).thenReturn(new AuthorizeBuyerRes(false));
        // when & then
        assertThatThrownBy(() -> useCase.execute(new RetryPaymentCommand(1L, 3L))).extracting("errorCode").isEqualTo(PaymentException.FORBIDDEN);
        when(buyers.execute(any())).thenReturn(new AuthorizeBuyerRes(true));
        assertThatThrownBy(() -> useCase.execute(new RetryPaymentCommand(9L, 3L))).extracting("errorCode").isEqualTo(PaymentException.FORBIDDEN);
        assertThatThrownBy(() -> useCase.execute(new RetryPaymentCommand(1L, 99L))).extracting("errorCode").isEqualTo(PaymentException.NOT_FOUND);
        verify(payments, never()).saveAndFlush(any());
    }
}
