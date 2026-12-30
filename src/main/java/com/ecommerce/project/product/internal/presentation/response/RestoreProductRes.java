package com.ecommerce.project.product.internal.presentation.response;

import com.ecommerce.project.product.internal.application.result.RestoreProductResult;
import com.ecommerce.project.product.internal.domain.ProductStatus;

public record RestoreProductRes(Long productId, ProductStatus status) {
    public static RestoreProductRes from(final RestoreProductResult result) {
        return new RestoreProductRes(result.productId(), result.status());
    }
}
