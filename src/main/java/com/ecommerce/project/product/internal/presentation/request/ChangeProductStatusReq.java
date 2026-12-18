package com.ecommerce.project.product.internal.presentation.request;

import com.ecommerce.project.product.internal.application.command.ChangeProductStatusCommand;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ChangeProductStatusReq(
        @NotNull @Positive Long sellerId,
        @NotNull ProductStatus status
) {
    public ChangeProductStatusCommand toCommand(final Long productId) {
        return new ChangeProductStatusCommand(sellerId, productId, status);
    }
}
