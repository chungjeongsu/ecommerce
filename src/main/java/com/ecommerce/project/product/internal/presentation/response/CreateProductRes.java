package com.ecommerce.project.product.internal.presentation.response;

import com.ecommerce.project.product.internal.application.result.CreateProductResult;
import com.ecommerce.project.product.internal.domain.ProductStatus;

public record CreateProductRes(
        Long productId,
        Long sellerId,
        String name,
        String description,
        ProductStatus status
) {

    public static CreateProductRes from(final CreateProductResult result) {
        return new CreateProductRes(
                result.productId(),
                result.sellerId(),
                result.name(),
                result.description(),
                result.status()
        );
    }
}
