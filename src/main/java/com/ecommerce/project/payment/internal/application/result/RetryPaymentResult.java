package com.ecommerce.project.payment.internal.application.result;

import java.time.LocalDateTime;

public record RetryPaymentResult(
        Long paymentId,
        String pgOrderId,
        long amount,
        LocalDateTime expiresAt
) {
}
