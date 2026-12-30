package com.ecommerce.project.product.internal.application.command;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record RestoreProductCommand(
        @NotNull @Positive Long sellerId,
        @NotNull @Positive Long productId
) {
}
