package com.ecommerce.project.payment.internal.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.ecommerce.project.payment.api.request.PrepareOrderTerminationReq;
import com.ecommerce.project.payment.api.request.PrepareOrderTerminationReq.Purpose;
import com.ecommerce.project.payment.internal.domain.Payment;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PrepareOrderTerminationApiImplTest {
    private final PaymentRepository repository = mock(PaymentRepository.class);
    private final PrepareOrderTerminationApiImpl api = new PrepareOrderTerminationApiImpl(repository);
    private final LocalDateTime now = LocalDateTime.of(2026, 11, 26, 10, 0);

    @Test
    @DisplayName("주문 기한에 도달하면 결제별 기한과 관계없이 준비 결제를 모두 만료한다")
    void expiresAllReadyPayments() {
        // given
        Payment past = Payment.of(1L, 100, "past", "past-key", now.minusHours(1), now.minusMinutes(1));
        Payment future = Payment.of(1L, 100, "future", "future-key", now.minusHours(1), now.plusHours(1));
        when(repository.findAllByOrderIdOrderByIdAsc(1L)).thenReturn(List.of(past, future));
        // when
        var result = api.prepare(new PrepareOrderTerminationReq(1L, Purpose.EXPIRE, now, now));
        // then
        assertTrue(result.allowed());
        assertEquals(PaymentStatus.EXPIRED, past.getStatus());
        assertEquals(PaymentStatus.EXPIRED, future.getStatus());
    }

    @Test
    @DisplayName("확인되지 않은 과거 결제 이력이 있으면 준비 결제를 변경하지 않는다")
    void blocksUnknownHistory() {
        // given
        Payment unknown = Payment.of(1L, 100, "unknown", "unknown-key", now.minusHours(1), now.plusHours(1));
        unknown.startApproval("unknown-payment");
        unknown.markUnknown();
        Payment ready = Payment.of(1L, 100, "ready", "ready-key", now.minusHours(1), now.plusHours(1));
        Payment aborted = Payment.of(1L, 100, "aborted", "aborted-key", now.minusHours(1), now.plusHours(1));
        aborted.startApproval("aborted-payment");
        aborted.abort();
        when(repository.findAllByOrderIdOrderByIdAsc(1L)).thenReturn(List.of(unknown, ready, aborted));
        // when
        var result = api.prepare(new PrepareOrderTerminationReq(1L, Purpose.EXPIRE, now, now));
        // then
        assertFalse(result.allowed());
        assertEquals(PaymentStatus.READY, ready.getStatus());
        assertEquals(PaymentStatus.UNKNOWN, unknown.getStatus());
        assertEquals(PaymentStatus.ABORTED, aborted.getStatus());
    }
    @Test
    @DisplayName("취소 시 준비 결제는 유지하고 종료를 허용한다")
    void cancelKeepsReady() {
        // given
        Payment ready = Payment.of(1L, 100, "ready", "key", now.minusHours(1), now.plusHours(1));
        when(repository.findAllByOrderIdOrderByIdAsc(1L)).thenReturn(List.of(ready));
        // when
        var result = api.prepare(new PrepareOrderTerminationReq(1L, Purpose.CANCEL, now, now.plusHours(1)));
        // then
        assertTrue(result.allowed());
        assertEquals(PaymentStatus.READY, ready.getStatus());
    }

    @Test
    @DisplayName("주문 기한 전 만료는 결제 이력을 변경하지 않는다")
    void rejectsEarlyExpiration() {
        // given
        var request = new PrepareOrderTerminationReq(1L, Purpose.EXPIRE, now, now.plusSeconds(1));
        // when & then
        assertThrows(IllegalStateException.class, () -> api.prepare(request));
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("결제 이력이 없으면 주문 만료를 허용한다")
    void allowsEmptyHistory() {
        // given
        when(repository.findAllByOrderIdOrderByIdAsc(1L)).thenReturn(List.of());
        // when
        var result = api.prepare(new PrepareOrderTerminationReq(1L, Purpose.EXPIRE, now, now.minusSeconds(1)));
        // then
        assertTrue(result.allowed());
    }

    @Test
    @DisplayName("종료된 결제 이력은 주문 만료를 막지 않고 상태가 유지된다")
    void allowsTerminatedHistory() {
        // given
        Payment aborted = Payment.of(1L, 100, "aborted", "aborted-key", now.minusHours(1), now.plusHours(1));
        aborted.startApproval("aborted-payment");
        aborted.abort();
        Payment expired = Payment.of(1L, 100, "expired", "expired-key", now.minusHours(1), now.minusMinutes(1));
        expired.expire(now);
        when(repository.findAllByOrderIdOrderByIdAsc(1L)).thenReturn(List.of(aborted, expired));
        // when
        var result = api.prepare(new PrepareOrderTerminationReq(1L, Purpose.EXPIRE, now, now.minusSeconds(1)));
        // then
        assertTrue(result.allowed());
        assertEquals(PaymentStatus.ABORTED, aborted.getStatus());
        assertEquals(PaymentStatus.EXPIRED, expired.getStatus());
    }
    @Test
    @DisplayName("승인 진행과 결제 성공 이력은 준비 결제의 부분 만료를 막는다")
    void blocksInProgressAndDone() {
        // given
        for (boolean done : List.of(false, true)) {
            Payment blocking = Payment.of(1L, 100, "blocking", "blocking-key", now.minusHours(1), now.plusHours(1));
            blocking.startApproval("payment");
            if (done) blocking.complete();
            Payment ready = Payment.of(1L, 100, "ready", "ready-key", now.minusHours(1), now.plusHours(1));
            when(repository.findAllByOrderIdOrderByIdAsc(1L)).thenReturn(List.of(ready, blocking));
            // when
            var result = api.prepare(new PrepareOrderTerminationReq(1L, Purpose.EXPIRE, now, now));
            // then
            assertFalse(result.allowed());
            assertEquals(PaymentStatus.READY, ready.getStatus());
        }
    }
}
