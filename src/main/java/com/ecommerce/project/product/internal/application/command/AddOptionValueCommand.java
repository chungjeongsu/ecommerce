package com.ecommerce.project.product.internal.application.command;

public record AddOptionValueCommand(Long sellerId, Long productId, Long optionId, String name) {
}
