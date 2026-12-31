package com.ecommerce.project.inventory.internal.presentation.request;

import com.ecommerce.project.inventory.internal.application.command.CreateInventoryCommand;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateInventoryReq(
        @NotNull
        @Positive
        Long sellerId,
        @NotNull
        @Min(0)
        Integer totalQuantity
) {
    public CreateInventoryCommand toCommand(final Long variantId) {
        return new CreateInventoryCommand(sellerId, variantId, totalQuantity);
    }
}
