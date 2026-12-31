package com.ecommerce.project.payment.internal.presentation.response;

import com.ecommerce.project.payment.internal.application.result.RetryPaymentResult;
import java.time.LocalDateTime;

public record RetryPaymentRes(
        Long paymentId,
        String pgOrderId,
        long amount,
        LocalDateTime expiresAt
) {

    public static RetryPaymentRes from(final RetryPaymentResult result) {
        return new RetryPaymentRes(
                result.paymentId(),
                result.pgOrderId(),
                result.amount(),
                result.expiresAt()
        );
    }
}
