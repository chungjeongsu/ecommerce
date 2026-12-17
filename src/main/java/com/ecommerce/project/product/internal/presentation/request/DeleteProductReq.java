package com.ecommerce.project.product.internal.presentation.request;

import com.ecommerce.project.product.internal.application.command.DeleteProductCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record DeleteProductReq(@NotNull @Positive Long sellerId) {
    public DeleteProductCommand toCommand(final Long productId) {
        return new DeleteProductCommand(sellerId, productId);
    }
}
