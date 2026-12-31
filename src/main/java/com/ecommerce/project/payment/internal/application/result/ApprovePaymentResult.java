package com.ecommerce.project.payment.internal.application.result;

import com.ecommerce.project.payment.internal.domain.PaymentStatus;

public record ApprovePaymentResult(
        Long paymentId,
        Long orderId,
        long amount,
        PaymentStatus status
) {
}
