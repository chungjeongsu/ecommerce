package com.ecommerce.project.product.internal.application.result;

import com.ecommerce.project.product.internal.domain.ProductStatus;

public record ChangeProductStatusResult(Long productId, ProductStatus status) {
}
