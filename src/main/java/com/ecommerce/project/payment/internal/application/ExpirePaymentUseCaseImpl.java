package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.order.api.GetPaymentOrderApi;
import com.ecommerce.project.order.api.request.GetPaymentOrderReq;
import com.ecommerce.project.payment.internal.application.result.PaymentProcessingResult;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import com.ecommerce.project.payment.internal.exception.PaymentException;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ExpirePaymentUseCaseImpl {

    private final PaymentRepository paymentRepository;
    private final GetPaymentOrderApi getPaymentOrderApi;
    private final Clock clock;

    public record Snapshot(
            PaymentProcessingResult processing,
            PaymentStatus status,
            boolean queryPg
    ) {
    }

    @Transactional
    public Snapshot prepare(final Long paymentId) {
        var orderId = paymentRepository.findOrderIdByPaymentId(paymentId)
                .orElseThrow(() -> new BusinessException(PaymentException.NOT_FOUND));
        getPaymentOrderApi.execute(new GetPaymentOrderReq(orderId));
        var orderPayments = paymentRepository.findByOrderIdOrderByIdAsc(orderId);
        var payment = orderPayments.stream().filter(candidate -> Objects.equals(candidate.getId(), paymentId)).findFirst()
                .orElseThrow(() -> new BusinessException(PaymentException.NOT_FOUND));
        var now = LocalDateTime.now(clock);
        boolean paymentExpired = !payment.getExpiresAt().isAfter(now);
        if (paymentExpired && payment.getStatus() == PaymentStatus.READY) {
            payment.expire(now);
        }
        return new Snapshot(new PaymentProcessingResult(paymentId, orderId, payment.getAmount(), payment.getPgPaymentKey(),
                payment.getPgOrderId(), payment.getPgApprovalIdempotencyKey()), payment.getStatus(),
                paymentExpired && (payment.getStatus() == PaymentStatus.IN_PROGRESS || payment.getStatus() == PaymentStatus.UNKNOWN));
    }
}
