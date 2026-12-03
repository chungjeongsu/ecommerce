package com.ecommerce.project.product.internal.presentation.response;

import com.ecommerce.project.product.internal.application.result.UpdateProductResult;
import com.ecommerce.project.product.internal.domain.ProductStatus;

public record UpdateProductRes(
        Long productId,
        String name,
        String description,
        ProductStatus status
) {

    public static UpdateProductRes from(final UpdateProductResult result) {
        return new UpdateProductRes(
                result.productId(),
                result.name(),
                result.description(),
                result.status()
        );
    }
}
