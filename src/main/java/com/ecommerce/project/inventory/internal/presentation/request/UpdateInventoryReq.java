package com.ecommerce.project.inventory.internal.presentation.request;

import com.ecommerce.project.inventory.internal.application.command.UpdateInventoryCommand;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record UpdateInventoryReq(
        @NotNull
        @Positive
        Long sellerId,
        @NotNull
        @Min(0)
        Integer totalQuantity
) {
    public UpdateInventoryCommand toCommand(final Long variantId) {
        return new UpdateInventoryCommand(sellerId, variantId, totalQuantity);
    }
}
