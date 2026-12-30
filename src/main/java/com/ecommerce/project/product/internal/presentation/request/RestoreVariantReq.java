package com.ecommerce.project.product.internal.presentation.request;

import com.ecommerce.project.product.internal.application.command.RestoreVariantCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record RestoreVariantReq(@NotNull @Positive Long sellerId) {
    public RestoreVariantCommand toCommand(final Long variantId) {
        return new RestoreVariantCommand(sellerId, variantId);
    }
}
