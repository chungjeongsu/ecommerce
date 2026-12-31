package com.ecommerce.project.payment.internal.presentation.request;

import com.ecommerce.project.payment.internal.application.command.RetryPaymentCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record RetryPaymentReq(
        @NotNull
        @Positive
        Long buyerId
) {

    public RetryPaymentCommand toCommand(final Long paymentId) {
        return new RetryPaymentCommand(buyerId, paymentId);
    }
}
