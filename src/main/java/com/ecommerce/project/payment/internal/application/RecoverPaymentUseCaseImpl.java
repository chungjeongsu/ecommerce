package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.order.api.GetPaymentOrderApi;
import com.ecommerce.project.order.api.request.GetPaymentOrderReq;
import com.ecommerce.project.payment.internal.application.result.PaymentProcessingResult;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import com.ecommerce.project.payment.internal.exception.PaymentException;
import com.ecommerce.project.payment.internal.infra.response.PgPaymentRes;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RecoverPaymentUseCaseImpl {

    private final PaymentRepository paymentRepository;
    private final GetPaymentOrderApi getPaymentOrderApi;

    public record Snapshot(
            PaymentProcessingResult processing,
            PaymentStatus status
    ) {
        public boolean recoverable() {
            return status == PaymentStatus.UNKNOWN || status == PaymentStatus.IN_PROGRESS;
        }
    }

    @Transactional
    public Snapshot prepare(final Long paymentId) {
        var orderId = paymentRepository.findOrderIdByPaymentId(paymentId)
                .orElseThrow(() -> new BusinessException(PaymentException.NOT_FOUND));
        getPaymentOrderApi.execute(new GetPaymentOrderReq(orderId));
        var payment = paymentRepository.findByOrderIdOrderByIdAsc(orderId).stream()
                .filter(candidate -> Objects.equals(candidate.getId(), paymentId)).findFirst()
                .orElseThrow(() -> new BusinessException(PaymentException.NOT_FOUND));
        return new Snapshot(new PaymentProcessingResult(paymentId, orderId, payment.getAmount(),
                payment.getPgPaymentKey(), payment.getPgOrderId(), payment.getPgApprovalIdempotencyKey()), payment.getStatus());
    }

    public boolean shouldRetry(final Snapshot snapshot, final PgPaymentRes pg) {
        if (snapshot.status() != PaymentStatus.UNKNOWN) {
            return false;
        }
        return pg == null || pg.status() == PgPaymentRes.Status.UNKNOWN || pg.status() == PgPaymentRes.Status.IN_PROGRESS;
    }
}
