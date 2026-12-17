package com.ecommerce.project.product.internal.presentation.request;

import com.ecommerce.project.product.internal.application.command.DeleteOptionCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record DeleteOptionReq(@NotNull @Positive Long sellerId) {
    public DeleteOptionCommand toCommand(final Long productId, final Long optionId) {
        return new DeleteOptionCommand(sellerId, productId, optionId);
    }
}
