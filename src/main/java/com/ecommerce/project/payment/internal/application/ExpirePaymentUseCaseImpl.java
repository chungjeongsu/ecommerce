package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.payment.internal.domain.*;
import com.ecommerce.project.payment.internal.exception.PaymentException;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import com.ecommerce.project.payment.internal.application.result.*;
import com.ecommerce.project.order.api.*;
import com.ecommerce.project.order.api.request.*;
import java.time.*;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ExpirePaymentUseCaseImpl {
    private final PaymentRepository payments;
    private final GetPaymentOrderApi orders;
    private final Clock clock;

    public record Snapshot(PaymentProcessingResult processing, PaymentStatus status, boolean queryPg) {}

    @Transactional
    public Snapshot prepare(Long id) {
        var orderId = payments.findOrderIdByPaymentId(id)
                .orElseThrow(() -> new BusinessException(PaymentException.NOT_FOUND));
        orders.execute(new GetPaymentOrderReq(orderId));
        var all = payments.findByOrderIdOrderByIdAsc(orderId);
        var payment = all.stream().filter(p -> Objects.equals(p.getId(), id)).findFirst()
                .orElseThrow(() -> new BusinessException(PaymentException.NOT_FOUND));
        var now = LocalDateTime.now(clock);
        boolean due = !payment.getExpiresAt().isAfter(now);
        if (due && payment.getStatus() == PaymentStatus.READY) {
            payment.expire(now);
        }
        return new Snapshot(new PaymentProcessingResult(id, orderId, payment.getAmount(), payment.getPgPaymentKey(),
                payment.getPgOrderId(), payment.getPgApprovalIdempotencyKey()), payment.getStatus(),
                due && (payment.getStatus() == PaymentStatus.IN_PROGRESS || payment.getStatus() == PaymentStatus.UNKNOWN));
    }
}
