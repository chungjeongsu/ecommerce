package com.ecommerce.project.order.internal.presentation.request;

import com.ecommerce.project.order.internal.application.command.CancelOrderCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

public record CancelOrderReq(
        @NotNull
        @Positive
        Long buyerId
) {

    public CancelOrderCommand toCommand(final UUID orderCode) {
        return new CancelOrderCommand(buyerId, orderCode);
    }
}
