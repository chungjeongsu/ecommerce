package com.ecommerce.project.payment.internal.application.result;

import com.ecommerce.project.payment.internal.domain.PaymentStatus;

public record ExpirePaymentResult(
        Long paymentId,
        PaymentStatus status
) {
}
