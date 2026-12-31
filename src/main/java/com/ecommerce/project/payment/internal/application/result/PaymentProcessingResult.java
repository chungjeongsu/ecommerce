package com.ecommerce.project.payment.internal.application.result;

public record PaymentProcessingResult(
        Long paymentId,
        Long orderId,
        long amount,
        String pgPaymentKey,
        String pgOrderId,
        String approvalIdempotencyKey
) {
}
