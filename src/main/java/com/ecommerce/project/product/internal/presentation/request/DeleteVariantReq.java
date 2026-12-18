package com.ecommerce.project.product.internal.presentation.request;

import com.ecommerce.project.product.internal.application.command.DeleteVariantCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record DeleteVariantReq(@NotNull @Positive Long sellerId) {
    public DeleteVariantCommand toCommand(final Long variantId) {
        return new DeleteVariantCommand(sellerId, variantId);
    }
}
