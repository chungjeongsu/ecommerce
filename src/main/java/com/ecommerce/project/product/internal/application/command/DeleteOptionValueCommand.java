package com.ecommerce.project.product.internal.application.command;

public record DeleteOptionValueCommand(Long sellerId, Long productId, Long optionId, Long valueId) {
}
