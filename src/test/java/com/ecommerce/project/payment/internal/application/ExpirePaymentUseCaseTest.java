package com.ecommerce.project.payment.internal.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.ecommerce.project.payment.internal.domain.*;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import com.ecommerce.project.order.api.*;
import com.ecommerce.project.order.api.response.*;
import com.ecommerce.project.inventory.api.ReleaseInventoryReservationApi;
import com.ecommerce.project.payment.internal.infra.client.PgClient;
import com.ecommerce.project.payment.internal.infra.response.PgPaymentRes;
import com.ecommerce.project.payment.internal.application.command.ExpirePaymentCommand;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.EnumSource;

class ExpirePaymentUseCaseTest {
    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 1})
    @DisplayName("준비 결제는 기한 동일 시각부터 주문과 예약을 함께 만료한다")
    void deadline(int seconds) {
        // given
        var deadline = LocalDateTime.of(2026, 1, 1, 1, 0);
        var clock = Clock.fixed(deadline.plusSeconds(seconds).toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        var payments = mock(PaymentRepository.class);
        var orders = mock(GetPaymentOrderApi.class);
        var expired = mock(ExpireOrderByPaymentApi.class);
        var release = mock(ReleaseInventoryReservationApi.class);
        var payment = Payment.of(1L, 100, "order", "idempotency", deadline.minusHours(1), deadline);
        when(payments.findOrderIdByPaymentId(1L)).thenReturn(Optional.of(1L));
        when(orders.execute(any())).thenReturn(new GetPaymentOrderRes(1L, 2L, 100, deadline, PaymentOrderStatus.ACCEPTED, java.util.List.of(new GetPaymentOrderRes.Item(1L, 2L, 1))));
        when(payments.findByOrderIdOrderByIdAsc(1L)).thenReturn(List.of(payment));
        org.springframework.test.util.ReflectionTestUtils.setField(payment, "id", 1L);
        // when
        var result = new ExpirePaymentUseCaseImpl(payments, orders, expired, release, clock).prepare(1L);
        // then
        assertThat(result.status()).isEqualTo(seconds < 0 ? PaymentStatus.READY : PaymentStatus.EXPIRED);
        if (seconds < 0) verifyNoInteractions(expired, release);
        else { verify(expired).execute(any()); verify(release).execute(any()); }
    }

    @ParameterizedTest
    @EnumSource(value = PgPaymentRes.Status.class, names = {"UNKNOWN", "IN_PROGRESS"})
    @DisplayName("PG 미확정 결과는 로컬 상태를 변경하거나 승인을 재요청하지 않는다")
    void uncertain(PgPaymentRes.Status status) {
        // given
        var impl = mock(ExpirePaymentUseCaseImpl.class);
        var approval = mock(ApprovePaymentUseCaseImpl.class);
        var pg = mock(PgClient.class);
        var processing = new com.ecommerce.project.payment.internal.application.result.PaymentProcessingResult(1L, 2L, 100, "key", "order", "idempotency");
        when(impl.prepare(1L)).thenReturn(new ExpirePaymentUseCaseImpl.Snapshot(processing, PaymentStatus.IN_PROGRESS, true));
        when(pg.findByPaymentKey("key")).thenReturn(new PgPaymentRes("key", "order", 100, status, status.name()));
        // when
        var result = new ExpirePaymentUseCaseFacade(impl, approval, pg).execute(new ExpirePaymentCommand(1L));
        // then
        assertThat(result.status()).isEqualTo(PaymentStatus.IN_PROGRESS);
        verifyNoInteractions(approval);
        verify(pg, never()).approve(any());
    }
}
