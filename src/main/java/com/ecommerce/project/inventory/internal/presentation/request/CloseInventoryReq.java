package com.ecommerce.project.inventory.internal.presentation.request;

import com.ecommerce.project.inventory.internal.application.command.CloseInventoryCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CloseInventoryReq(
        @NotNull
        @Positive
        Long sellerId
) {
    public CloseInventoryCommand toCommand(final Long variantId) {
        return new CloseInventoryCommand(sellerId, variantId);
    }
}
