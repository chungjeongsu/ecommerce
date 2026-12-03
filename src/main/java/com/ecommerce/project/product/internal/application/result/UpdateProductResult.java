package com.ecommerce.project.product.internal.application.result;

import com.ecommerce.project.product.internal.domain.ProductStatus;

public record UpdateProductResult(
        Long productId,
        String name,
        String description,
        ProductStatus status
) {
}
