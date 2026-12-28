package com.ecommerce.project.payment.internal.persist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.ecommerce.project.payment.internal.domain.Payment;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import com.ecommerce.project.support.MySqlDataJpaTest;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

@MySqlDataJpaTest
class PaymentRepositoryTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 11, 26, 10, 0);
    private static final LocalDateTime EXPIRES_AT = CREATED_AT.plusMinutes(15);

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PaymentRepository paymentRepository;

    @Test
    @DisplayName("Payment Repository로 승인 진행 중인 결제를 저장하고 조회할 수 있다")
    void payment_can_be_saved_and_found() {
        // given
        Payment payment = createPayment(1L, "pg-order-1", "idempotency-key-1");
        payment.startApproval("PaymentKey-1");

        // when
        Payment savedPayment = paymentRepository.saveAndFlush(payment);
        Long paymentId = savedPayment.getId();
        entityManager.clear();
        Payment foundPayment = paymentRepository.findById(paymentId).orElseThrow();

        // then
        assertNotNull(paymentId);
        assertEquals(1L, foundPayment.getOrderId());
        assertEquals(10_000L, foundPayment.getAmount());
        assertEquals(PaymentStatus.IN_PROGRESS, foundPayment.getStatus());
        assertEquals("pg-order-1", foundPayment.getPgOrderId());
        assertEquals("PaymentKey-1", foundPayment.getPgPaymentKey());
        assertEquals("idempotency-key-1", foundPayment.getPgApprovalIdempotencyKey());
        assertEquals(CREATED_AT, foundPayment.getCreatedAt());
        assertEquals(EXPIRES_AT, foundPayment.getExpiresAt());
    }

    @Test
    @DisplayName("하나의 주문에 여러 결제를 저장할 수 있다")
    void multiple_payments_for_same_order_are_allowed() {
        // given
        Payment first = createPayment(1L, "pg-order-1", "idempotency-key-1");
        Payment second = createPayment(1L, "pg-order-2", "idempotency-key-2");

        // when
        paymentRepository.saveAndFlush(first);
        paymentRepository.saveAndFlush(second);

        // then
        assertEquals(2L, paymentRepository.count());
    }

    @Test
    @DisplayName("PG 주문번호는 결제 간에 중복될 수 없다")
    void pg_order_id_must_be_unique() {
        // given
        paymentRepository.saveAndFlush(
                createPayment(1L, "duplicated-pg-order", "idempotency-key-1")
        );

        // when & then
        assertThrows(
                DataIntegrityViolationException.class,
                () -> paymentRepository.saveAndFlush(
                        createPayment(2L, "duplicated-pg-order", "idempotency-key-2")
                )
        );
    }

    @Test
    @DisplayName("PG 승인 멱등키는 결제 간에 중복될 수 없다")
    void approval_idempotency_key_must_be_unique() {
        // given
        paymentRepository.saveAndFlush(
                createPayment(1L, "pg-order-1", "duplicated-idempotency-key")
        );

        // when & then
        assertThrows(
                DataIntegrityViolationException.class,
                () -> paymentRepository.saveAndFlush(
                        createPayment(2L, "pg-order-2", "duplicated-idempotency-key")
                )
        );
    }

    @Test
    @DisplayName("PG 결제 키는 대소문자를 구분해 그대로 조회한다")
    void pg_payment_key_is_case_sensitive() {
        // given
        Payment upperCaseKeyPayment = createPayment(1L, "pg-order-1", "idempotency-key-1");
        Payment lowerCaseKeyPayment = createPayment(2L, "pg-order-2", "idempotency-key-2");
        upperCaseKeyPayment.startApproval("PaymentKey");
        lowerCaseKeyPayment.startApproval("paymentkey");
        paymentRepository.saveAndFlush(upperCaseKeyPayment);
        paymentRepository.saveAndFlush(lowerCaseKeyPayment);
        entityManager.clear();

        // when & then
        assertEquals(
                upperCaseKeyPayment.getId(),
                paymentRepository.findByPgPaymentKey("PaymentKey").orElseThrow().getId()
        );
        assertEquals(
                lowerCaseKeyPayment.getId(),
                paymentRepository.findByPgPaymentKey("paymentkey").orElseThrow().getId()
        );
    }

    @Test
    @DisplayName("동일한 PG 결제 키는 여러 결제에 저장할 수 없다")
    void pg_payment_key_must_be_unique() {
        // given
        Payment first = createPayment(1L, "pg-order-1", "idempotency-key-1");
        Payment second = createPayment(2L, "pg-order-2", "idempotency-key-2");
        first.startApproval("duplicated-payment-key");
        second.startApproval("duplicated-payment-key");
        paymentRepository.saveAndFlush(first);

        // when & then
        assertThrows(
                DataIntegrityViolationException.class,
                () -> paymentRepository.saveAndFlush(second)
        );
    }

    @Test
<<<<<<< HEAD
    @DisplayName("완료 결제 존재 여부는 주문과 상태를 함께 구분한다")
    void completedPaymentIsScopedToOrder() {
        // given
        Payment completed = createPayment(1L, "completed-order", "completed-key");
        completed.startApproval("completed-payment");
        completed.complete();
        paymentRepository.saveAndFlush(completed);
        paymentRepository.saveAndFlush(createPayment(2L, "ready-order", "ready-key"));
        entityManager.clear();

        // when & then
        assertEquals(true, paymentRepository.existsByOrderIdAndStatus(1L, PaymentStatus.DONE));
        assertEquals(false, paymentRepository.existsByOrderIdAndStatus(2L, PaymentStatus.DONE));
        assertEquals(false, paymentRepository.existsByOrderIdAndStatus(3L, PaymentStatus.DONE));
    }

    @Test
    @DisplayName("결제의 주문을 찾고 같은 주문의 결제만 ID 순서로 잠금 조회한다")
    void findsOrderAndLocksPaymentsInIdOrder() {
        // given
        Payment first = paymentRepository.saveAndFlush(createPayment(1L, "order-a", "key-a"));
        paymentRepository.saveAndFlush(createPayment(2L, "order-b", "key-b"));
        Payment second = paymentRepository.saveAndFlush(createPayment(1L, "order-c", "key-c"));
        entityManager.clear();

        // when
        var orderId = paymentRepository.findOrderIdByPaymentId(first.getId());
        var payments = paymentRepository.findByOrderIdOrderByIdAsc(1L);

        // then
        assertEquals(1L, orderId.orElseThrow());
        assertEquals(List.of(first.getId(), second.getId()), payments.stream().map(Payment::getId).toList());
        assertEquals(true, paymentRepository.findOrderIdByPaymentId(-1L).isEmpty());
        assertEquals(true, paymentRepository.findByOrderIdOrderByIdAsc(-1L).isEmpty());
    }

    @Test
    @DisplayName("미확정과 오래 진행 중인 결제만 ID 커서와 배치 크기로 조회한다")
    void recoveryCandidates() {
        // given
        var unknown = createPayment(10L, "unknown", "unknown-key");
        unknown.startApproval("unknown-payment", CREATED_AT.plusMinutes(10));
        unknown.markUnknown();
        var stalled = createPayment(11L, "stalled", "stalled-key");
        stalled.startApproval("stalled-payment", CREATED_AT.plusMinutes(5));
        var recent = createPayment(12L, "recent", "recent-key");
        recent.startApproval("recent-payment", CREATED_AT.plusMinutes(6));
        var done = createPayment(13L, "done", "done-key");
        done.startApproval("done-payment", CREATED_AT);
        done.complete();
        paymentRepository.saveAllAndFlush(List.of(unknown, stalled, recent, done,
                createPayment(14L, "ready", "ready-key")));
        entityManager.clear();
        // when
        var first = paymentRepository.findRecoveryCandidates(0L, CREATED_AT.plusMinutes(5), org.springframework.data.domain.PageRequest.of(0, 1));
        var second = paymentRepository.findRecoveryCandidates(first.getFirst(), CREATED_AT.plusMinutes(5), org.springframework.data.domain.PageRequest.of(0, 10));
        // then
        assertEquals(List.of(unknown.getId()), first);
        assertEquals(List.of(stalled.getId()), second);
    }

    @Test
    @DisplayName("만료 후보는 기한과 미종료 상태를 확인하고 ID 커서로 이어 조회한다")
    void expirationCandidates() {
        // given
        var ready = createPayment(20L, "expire-ready", "expire-ready-key");
        var unknown = createPayment(21L, "expire-unknown", "expire-unknown-key");
        unknown.startApproval("expire-key", CREATED_AT);
        unknown.markUnknown();
        var done = createPayment(22L, "expire-done", "expire-done-key");
        done.startApproval("expire-done-payment", CREATED_AT);
        done.complete();
        paymentRepository.saveAllAndFlush(List.of(ready, unknown, done));
        // when
        var before = paymentRepository.findExpirationCandidates(0L, EXPIRES_AT.minusSeconds(1), org.springframework.data.domain.PageRequest.of(0, 1));
        var first = paymentRepository.findExpirationCandidates(0L, EXPIRES_AT, org.springframework.data.domain.PageRequest.of(0, 1));
        var next = paymentRepository.findExpirationCandidates(first.getFirst(), EXPIRES_AT.plusSeconds(1), org.springframework.data.domain.PageRequest.of(0, 10));
        // then
        assertEquals(List.of(), before);
        assertEquals(List.of(ready.getId()), first);
        assertEquals(List.of(unknown.getId()), next);
=======
    @DisplayName("주문 결제 이력을 빠짐없이 ID 순서로 잠금 조회한다")
    void locksAllPaymentHistoryInIdOrder() {
        // given
        Payment first = paymentRepository.saveAndFlush(createPayment(100L, "history-1", "history-key-1"));
        paymentRepository.saveAndFlush(createPayment(101L, "history-other", "history-key-other"));
        Payment second = paymentRepository.saveAndFlush(createPayment(100L, "history-2", "history-key-2"));
        entityManager.clear();
        // when
        var payments = paymentRepository.findAllByOrderIdOrderByIdAsc(100L);
        // then
        assertEquals(java.util.List.of(first.getId(), second.getId()), payments.stream().map(Payment::getId).toList());
>>>>>>> origin/main
    }

    private Payment createPayment(
            final Long orderId,
            final String pgOrderId,
            final String idempotencyKey
    ) {
        return Payment.of(
                orderId,
                10_000L,
                pgOrderId,
                idempotencyKey,
                CREATED_AT,
                EXPIRES_AT
        );
    }
}
