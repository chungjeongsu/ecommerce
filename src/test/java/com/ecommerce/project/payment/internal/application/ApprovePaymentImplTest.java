package com.ecommerce.project.payment.internal.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.*;
import com.ecommerce.project.order.api.*;
import com.ecommerce.project.order.api.response.*;
import com.ecommerce.project.payment.internal.application.command.*;
import com.ecommerce.project.payment.internal.application.result.*;
import com.ecommerce.project.payment.internal.domain.*;
import com.ecommerce.project.payment.internal.infra.response.*;
import com.ecommerce.project.payment.internal.persist.*;
import com.ecommerce.project.user.api.*;
import com.ecommerce.project.user.api.response.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

class ApprovePaymentImplTest {
    com.ecommerce.project.inventory.api.GetOrderReservationStatusApi reservations = org.mockito.Mockito.mock(com.ecommerce.project.inventory.api.GetOrderReservationStatusApi.class, invocation -> new com.ecommerce.project.inventory.api.response.GetOrderReservationStatusRes(true));

    AuthorizeBuyerApi buyers = mock(AuthorizeBuyerApi.class);
    GetPaymentOrderApi orders = mock(GetPaymentOrderApi.class);
    ExpireOrderByPaymentApi expired = mock(ExpireOrderByPaymentApi.class);
    CancelOrderByPaymentApi cancel = mock(CancelOrderByPaymentApi.class);
    ConfirmInventoryReservationApi confirm = mock(ConfirmInventoryReservationApi.class);
    ReleaseInventoryReservationApi release = mock(ReleaseInventoryReservationApi.class);
    PaymentRepository repository = mock(PaymentRepository.class);
    Clock clock = Clock.fixed(Instant.parse("2026-12-01T00:00:00Z"), ZoneOffset.UTC);
    LocalDateTime now = LocalDateTime.now(clock);
    Payment payment;
    ApprovePaymentUseCaseImpl impl;
    ApprovePaymentCommand command = new ApprovePaymentCommand(1L, 2L, "key");
    PaymentProcessingResult processing = new PaymentProcessingResult(1L, 3L, 100, "key", "pg-order", "idem");
    @BeforeEach void setup() {
        payment = Payment.of(3L, 100, "pg-order", "idem", now, now.plusHours(1));
        ReflectionTestUtils.setField(payment, "id", 1L);
        when(buyers.execute(any())).thenReturn(new AuthorizeBuyerRes(true));
        when(repository.findOrderIdByPaymentId(1L)).thenReturn(Optional.of(3L));
        when(repository.findByOrderIdOrderByIdAsc(3L)).thenReturn(List.of(payment));
        when(orders.execute(any())).thenReturn(new GetPaymentOrderRes(3L, 2L, 100, now.plusHours(1), PaymentOrderStatus.ACCEPTED, java.util.List.of(new GetPaymentOrderRes.Item(1L, 2L, 1))));
        impl = new ApprovePaymentUseCaseImpl(buyers, orders, cancel, expired, confirm, release, repository, clock, reservations);
    }
    @Test @DisplayName("승인 시작은 저장된 금액과 키를 전달하고 진행 상태를 저장한다")
    void starts() {
        // given
        // when
        var result = impl.startApproval(command);
        // then
        var sequence = inOrder(orders, repository, reservations);
        sequence.verify(orders).execute(any());
        sequence.verify(repository).findByOrderIdOrderByIdAsc(3L);
        sequence.verify(repository).flush();
        sequence.verify(reservations).execute(any());
        assertThat(result.processing()).isEqualTo(processing);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.IN_PROGRESS);
    }
    @Test @DisplayName("권한 없음과 미존재 결제를 거부한다")
    void unauthorizedAndMissing() {
        // given
        when(buyers.execute(any())).thenReturn(new AuthorizeBuyerRes(false));
        // when & then
        assertThatThrownBy(() -> impl.startApproval(command)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(orders);
        when(buyers.execute(any())).thenReturn(new AuthorizeBuyerRes(true));
        when(repository.findOrderIdByPaymentId(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> impl.startApproval(command)).isInstanceOf(BusinessException.class);
    }
    @Test @DisplayName("소유자 상태 금액 기한이 다른 주문의 승인을 거부한다")
    void invalidOrder() {
        // given
        for (var order : List.of(new GetPaymentOrderRes(3L, 9L, 100, now.plusHours(1), PaymentOrderStatus.ACCEPTED, java.util.List.of(new GetPaymentOrderRes.Item(1L, 2L, 1))), new GetPaymentOrderRes(3L, 2L, 99, now.plusHours(1), PaymentOrderStatus.ACCEPTED, java.util.List.of(new GetPaymentOrderRes.Item(1L, 2L, 1))), new GetPaymentOrderRes(3L, 2L, 100, now, PaymentOrderStatus.ACCEPTED, java.util.List.of(new GetPaymentOrderRes.Item(1L, 2L, 1))), new GetPaymentOrderRes(3L, 2L, 100, now.plusHours(1), PaymentOrderStatus.CANCELLED, java.util.List.of(new GetPaymentOrderRes.Item(1L, 2L, 1))))) {
            when(orders.execute(any())).thenReturn(order);
            // when & then
            assertThatThrownBy(() -> impl.startApproval(command)).isInstanceOf(BusinessException.class);
            assertThat(payment.getStatus()).isEqualTo(PaymentStatus.READY);
        }
    }
    @Test @DisplayName("진행 중 동일 키는 기존 결과를 반환하고 다른 키는 거부한다")
    void repeatedStart() {
        // given
        payment.startApproval("key");
        // when & then
        assertThat(impl.startApproval(command).existing().status()).isEqualTo(PaymentStatus.IN_PROGRESS);
        assertThatThrownBy(() -> impl.startApproval(new ApprovePaymentCommand(1L, 2L, "other"))).isInstanceOf(BusinessException.class);
    }
    @ParameterizedTest @EnumSource(value=PaymentStatus.class, names={"IN_PROGRESS", "UNKNOWN", "DONE"})
    @DisplayName("같은 주문의 다른 진행 또는 완료 결제는 새 승인을 막는다")
    void competing(PaymentStatus state) {
        // given
        var other = Payment.of(3L, 100, "other", "other", now, now.plusHours(1));
        ReflectionTestUtils.setField(other, "id", 4L);
        other.startApproval("other");
        if (state == PaymentStatus.UNKNOWN) other.markUnknown();
        if (state == PaymentStatus.DONE) other.complete();
        when(repository.findByOrderIdOrderByIdAsc(3L)).thenReturn(List.of(payment, other));
        // when & then
        assertThatThrownBy(() -> impl.startApproval(command)).isInstanceOf(BusinessException.class);
    }
    @ParameterizedTest @EnumSource(PgPaymentRes.Status.class)
    @DisplayName("PG의 각 결과를 결제 상태와 공개 후속 API에 반영한다")
    void results(PgPaymentRes.Status status) {
        // given
        payment.startApproval("key");
        if (status == PgPaymentRes.Status.EXPIRED) when(orders.execute(any())).thenReturn(new GetPaymentOrderRes(3L, 2L, 100, now, PaymentOrderStatus.ACCEPTED, List.of(new GetPaymentOrderRes.Item(1L, 2L, 1))));
        // when
        var result = impl.applyResult(processing, new PgPaymentRes("key", "pg-order", 100, status, status.name()));
        // then
        assertThat(result.status()).isEqualTo(switch(status) {case SUCCESS -> PaymentStatus.DONE; case FINAL_FAILURE -> PaymentStatus.ABORTED; case EXPIRED -> PaymentStatus.EXPIRED; case UNKNOWN -> PaymentStatus.UNKNOWN; case IN_PROGRESS -> PaymentStatus.IN_PROGRESS;});
        if (status == PgPaymentRes.Status.SUCCESS) {  verify(confirm).execute(any()); }
        else if (status == PgPaymentRes.Status.EXPIRED) { verify(expired).execute(new com.ecommerce.project.order.api.request.ExpireOrderByPaymentReq(3L, now)); verify(release).execute(any()); verifyNoInteractions(cancel); }
        else if (status == PgPaymentRes.Status.FINAL_FAILURE) { verify(cancel).execute(any()); verify(release).execute(any()); }
        else verifyNoInteractions(cancel, expired, confirm, release);
    }
    @Test @DisplayName("기한 도달 후 주문 만료 API의 오류는 그대로 전달하고 예약을 해제하지 않는다")
    void prematureExpiry() {
        // given
        payment.startApproval("key");
        when(orders.execute(any())).thenReturn(new GetPaymentOrderRes(3L, 2L, 100, now, PaymentOrderStatus.ACCEPTED, List.of(new GetPaymentOrderRes.Item(1L, 2L, 1))));
        var failure = new BusinessException(com.ecommerce.project.payment.internal.exception.PaymentException.CONFLICT);
        doThrow(failure).when(expired).execute(new com.ecommerce.project.order.api.request.ExpireOrderByPaymentReq(3L, now));
        // when & then
        assertThatThrownBy(() -> impl.applyResult(processing, new PgPaymentRes("key", "pg-order", 100, PgPaymentRes.Status.EXPIRED, "EXPIRED"))).isSameAs(failure);
        assertThat(failure.getSuppressed()).extracting(Throwable::getMessage).containsExactly("expireOrder");
        verifyNoInteractions(cancel, release);
    }
    @Test @DisplayName("PG 식별자 금액 불일치는 후속 처리를 실행하지 않는다")
    void mismatches() {
        // given
        payment.startApproval("key");
        for (var pg : List.of(new PgPaymentRes("wrong", "pg-order", 100, PgPaymentRes.Status.SUCCESS, "DONE"), new PgPaymentRes("key", "wrong", 100, PgPaymentRes.Status.SUCCESS, "DONE"), new PgPaymentRes("key", "pg-order", 99, PgPaymentRes.Status.SUCCESS, "DONE"))) {
            // when & then
            assertThatThrownBy(() -> impl.applyResult(processing, pg)).isInstanceOf(BusinessException.class);
            assertThat(payment.getStatus()).isEqualTo(PaymentStatus.IN_PROGRESS);
        }
        verifyNoInteractions(cancel, expired, confirm, release);
    }
    @Test @DisplayName("동일 최종 결과는 후속 처리를 반복하지 않고 충돌 결과는 거부한다")
    void duplicateResult() {
        // given
        payment.startApproval("key"); payment.complete();
        // when & then
        assertThat(impl.applyResult(processing, new PgPaymentRes("key", "pg-order", 100, PgPaymentRes.Status.SUCCESS, "DONE")).status()).isEqualTo(PaymentStatus.DONE);
        assertThatThrownBy(() -> impl.applyResult(processing, new PgPaymentRes("key", "pg-order", 100, PgPaymentRes.Status.FINAL_FAILURE, "ABORTED"))).isInstanceOf(BusinessException.class);
        assertThat(impl.markUnknown(processing).status()).isEqualTo(PaymentStatus.DONE);
        verifyNoInteractions(cancel, expired, confirm, release);
    }
    @Test @DisplayName("불명확 상태의 반복 기록은 키와 상태를 보존한다")
    void repeatedUnknown() {
        // given
        payment.startApproval("key");
        // when
        impl.markUnknown(processing); impl.markUnknown(processing);
        // then
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.UNKNOWN);
        assertThat(payment.getPgPaymentKey()).isEqualTo("key");
    }
    @Test @DisplayName("후속 단계 실패에는 실제 실패 단계를 붙여 Facade에 전달한다")
    void failureStages() {
        // given
        payment.startApproval("key");
        var failure = new IllegalStateException("order failed");
        doThrow(failure).when(confirm).execute(any());
        // when & then
        assertThatThrownBy(() -> impl.applyResult(processing, new PgPaymentRes("key", "pg-order", 100, PgPaymentRes.Status.SUCCESS, "DONE"))).isSameAs(failure);
        assertThat(failure.getSuppressed()).extracting(Throwable::getMessage).containsExactly("confirmInventory");

    }
    @Test @DisplayName("결제 기한에 도달하면 승인 시작을 거부한다")
    void expiredPayment() {
        // given
        ReflectionTestUtils.setField(payment, "expiresAt", now);
        // when & then
        assertThatThrownBy(() -> impl.startApproval(command)).isInstanceOf(BusinessException.class);
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.READY);
    }

    @ParameterizedTest
    @EnumSource(value = PaymentStatus.class, names = {"DONE", "ABORTED", "EXPIRED"})
    @DisplayName("최종 결제에 늦게 도착한 불명확 PG 결과는 상태와 후속 처리를 보존한다")
    void preservesFinalStateForPendingResults(final PaymentStatus status) {
        // given
        payment.startApproval("key");
        switch (status) {
            case DONE -> payment.complete();
            case ABORTED -> payment.abort();
            case EXPIRED -> payment.expireByPgConfirmation();
            default -> throw new IllegalArgumentException("최종 상태가 필요합니다.");
        }

        // when & then
        for (var pgStatus : List.of(PgPaymentRes.Status.UNKNOWN, PgPaymentRes.Status.IN_PROGRESS)) {
            var result = impl.applyResult(processing,
                    new PgPaymentRes("key", "pg-order", 100, pgStatus, pgStatus.name()));
            assertThat(result.status()).isEqualTo(status);
            assertThat(payment.getStatus()).isEqualTo(status);
        }
        verifyNoInteractions(cancel, expired, confirm, release);
    }

}
