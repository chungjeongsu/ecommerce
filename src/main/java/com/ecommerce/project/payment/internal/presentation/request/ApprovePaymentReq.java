package com.ecommerce.project.payment.internal.presentation.request;

import com.ecommerce.project.payment.internal.application.command.ApprovePaymentCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ApprovePaymentReq(
        @NotNull
        @Positive
        Long buyerId,
        @NotBlank
        @Size(max = 200)
        String pgPaymentKey
) {

    public ApprovePaymentCommand toCommand(final Long paymentId) {
        return new ApprovePaymentCommand(paymentId, buyerId, pgPaymentKey);
    }
}
