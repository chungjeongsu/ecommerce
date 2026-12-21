package com.ecommerce.project.product.api.response;

public record GetInventoryVariantRes(Long sellerId, boolean productOnSale, boolean variantActive) {
}
