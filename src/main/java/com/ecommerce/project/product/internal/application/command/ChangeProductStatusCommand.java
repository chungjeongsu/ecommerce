package com.ecommerce.project.product.internal.application.command;

import com.ecommerce.project.product.internal.domain.ProductStatus;

public record ChangeProductStatusCommand(Long sellerId, Long productId, ProductStatus status) {
}
