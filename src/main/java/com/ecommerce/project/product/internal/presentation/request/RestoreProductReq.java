package com.ecommerce.project.product.internal.presentation.request;

import com.ecommerce.project.product.internal.application.command.RestoreProductCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record RestoreProductReq(@NotNull @Positive Long sellerId) {
    public RestoreProductCommand toCommand(final Long productId) {
        return new RestoreProductCommand(sellerId, productId);
    }
}
