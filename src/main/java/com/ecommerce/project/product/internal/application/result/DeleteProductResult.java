package com.ecommerce.project.product.internal.application.result;

import com.ecommerce.project.product.internal.domain.ProductStatus;

public record DeleteProductResult(Long productId, ProductStatus status) {
}
