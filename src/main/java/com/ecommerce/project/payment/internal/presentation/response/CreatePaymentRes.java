package com.ecommerce.project.payment.internal.presentation.response;

import com.ecommerce.project.payment.internal.application.result.CreatePaymentResult;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import java.time.LocalDateTime;

public record CreatePaymentRes(
        Long paymentId,
        Long orderId,
        long amount,
        PaymentStatus status,
        String pgOrderId,
        LocalDateTime expiresAt
) {

    public static CreatePaymentRes from(final CreatePaymentResult result) {
        return new CreatePaymentRes(
                result.paymentId(),
                result.orderId(),
                result.amount(),
                result.status(),
                result.pgOrderId(),
                result.expiresAt()
        );
    }
}
