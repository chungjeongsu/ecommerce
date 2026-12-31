package com.ecommerce.project.payment.internal.presentation.response;

import com.ecommerce.project.payment.internal.application.result.ApprovePaymentResult;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;

public record ApprovePaymentRes(
        Long paymentId,
        Long orderId,
        long amount,
        PaymentStatus status
) {

    public static ApprovePaymentRes from(final ApprovePaymentResult result) {
        return new ApprovePaymentRes(
                result.paymentId(),
                result.orderId(),
                result.amount(),
                result.status()
        );
    }
}
