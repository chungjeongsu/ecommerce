package com.ecommerce.project.product.internal.application.command;

public record RenameOptionValueCommand(Long sellerId, Long productId, Long optionId, Long valueId, String name) {
}
