package com.ecommerce.project.product.internal.presentation.response;

import com.ecommerce.project.product.internal.application.result.ChangeProductStatusResult;
import com.ecommerce.project.product.internal.domain.ProductStatus;

public record ChangeProductStatusRes(Long productId, ProductStatus status) {
    public static ChangeProductStatusRes from(final ChangeProductStatusResult result) {
        return new ChangeProductStatusRes(result.productId(), result.status());
    }
}
