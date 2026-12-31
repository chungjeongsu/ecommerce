package com.ecommerce.project.payment.internal.application.result;

import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import java.time.LocalDateTime;

public record CreatePaymentResult(
        Long paymentId,
        Long orderId,
        long amount,
        PaymentStatus status,
        String pgOrderId,
        LocalDateTime expiresAt
) {
}
