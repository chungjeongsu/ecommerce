package com.ecommerce.project.product.internal.application.command;

public record DeleteProductCommand(Long sellerId, Long productId) {
}
