package com.ecommerce.project.inventory.internal.application.command;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record UpdateInventoryCommand(
        @NotNull @Positive Long sellerId,
        @NotNull @Positive Long variantId,
        @Min(0) int totalQuantity
) {
}
