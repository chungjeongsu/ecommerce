package com.ecommerce.project.product.internal.application.result;

import com.ecommerce.project.product.internal.domain.ProductStatus;

public record ResumeProductResult(Long productId, ProductStatus status) {
}
