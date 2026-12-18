package com.ecommerce.project.product.internal.application.command;

public record RenameOptionCommand(Long sellerId, Long productId, Long optionId, String name) {
}
