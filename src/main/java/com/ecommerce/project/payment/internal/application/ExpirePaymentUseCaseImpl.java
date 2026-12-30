package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.payment.internal.domain.*;
import com.ecommerce.project.payment.internal.exception.PaymentException;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import com.ecommerce.project.payment.internal.application.result.*;
import com.ecommerce.project.order.api.*;
import com.ecommerce.project.order.api.request.*;
import com.ecommerce.project.inventory.api.ReleaseInventoryReservationApi;
import com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq;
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
    private final ExpireOrderByPaymentApi expired;
    private final ReleaseInventoryReservationApi release;
    private final Clock clock;

    public record Snapshot(PaymentProcessingResult processing, PaymentStatus status, boolean queryPg) {}

    @Transactional
    public Snapshot prepare(Long id) {
        var orderId = payments.findOrderIdByPaymentId(id)
                .orElseThrow(() -> new BusinessException(PaymentException.NOT_FOUND));
        var order = orders.execute(new GetPaymentOrderReq(orderId));
        var all = payments.findByOrderIdOrderByIdAsc(orderId);
        var payment = all.stream().filter(p -> Objects.equals(p.getId(), id)).findFirst()
                .orElseThrow(() -> new BusinessException(PaymentException.NOT_FOUND));
        var now = LocalDateTime.now(clock);
        boolean due = !payment.getExpiresAt().isAfter(now);
        if (order.status() == com.ecommerce.project.order.api.response.PaymentOrderStatus.ACCEPTED
                && due && payment.getStatus() == PaymentStatus.READY
                && !order.expiresAt().isAfter(now)
                && all.stream().noneMatch(p -> !Objects.equals(p.getId(), id)
                    && (p.getStatus() == PaymentStatus.IN_PROGRESS || p.getStatus() == PaymentStatus.UNKNOWN
                        || p.getStatus() == PaymentStatus.DONE))) {
            payment.expire(now);
            expired.execute(new ExpireOrderByPaymentReq(orderId, now));
            release.execute(new ReleaseInventoryReservationReq(orderId));
        }
        if (due && payment.getStatus() == PaymentStatus.READY
                && (order.status() != com.ecommerce.project.order.api.response.PaymentOrderStatus.ACCEPTED
                    || all.stream().anyMatch(p -> p.getStatus() == PaymentStatus.DONE))) {
            payment.expire(now);
        }
        return new Snapshot(new PaymentProcessingResult(id, orderId, payment.getAmount(), payment.getPgPaymentKey(),
                payment.getPgOrderId(), payment.getPgApprovalIdempotencyKey()), payment.getStatus(),
                due && (payment.getStatus() == PaymentStatus.IN_PROGRESS || payment.getStatus() == PaymentStatus.UNKNOWN));
    }
}
