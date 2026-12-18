package com.ecommerce.project.product.internal.presentation.request;

import com.ecommerce.project.product.internal.application.command.DeleteOptionValueCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record DeleteOptionValueReq(@NotNull @Positive Long sellerId) {
    public DeleteOptionValueCommand toCommand(final Long productId, final Long optionId, final Long valueId) {
        return new DeleteOptionValueCommand(sellerId, productId, optionId, valueId);
    }
}
