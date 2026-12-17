package com.ecommerce.project.product.internal.application.command;

public record DeleteOptionCommand(Long sellerId, Long productId, Long optionId) {
}
