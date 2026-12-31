package com.ecommerce.project.payment.internal.presentation.request;

import com.ecommerce.project.payment.internal.application.command.CreatePaymentCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

public record CreatePaymentReq(
        @NotNull
        @Positive
        Long buyerId,
        @NotNull
        @Positive
        Long orderId,
        @NotNull
        @PositiveOrZero
        Long amount
) {

    public CreatePaymentCommand toCommand() {
        return new CreatePaymentCommand(buyerId, orderId, amount);
    }
}
