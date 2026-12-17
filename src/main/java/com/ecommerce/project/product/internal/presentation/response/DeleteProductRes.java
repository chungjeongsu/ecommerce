package com.ecommerce.project.product.internal.presentation.response;

import com.ecommerce.project.product.internal.application.result.DeleteProductResult;
import com.ecommerce.project.product.internal.domain.ProductStatus;

public record DeleteProductRes(Long productId, ProductStatus status) {
    public static DeleteProductRes from(final DeleteProductResult result) {
        return new DeleteProductRes(result.productId(), result.status());
    }
}
