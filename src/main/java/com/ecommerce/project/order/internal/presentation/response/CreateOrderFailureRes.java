package com.ecommerce.project.order.internal.presentation.response;
import java.util.List;
public record CreateOrderFailureRes(List<Shortage> shortages) {
    public record Shortage(Long variantId, String displayName, int requestedQuantity, int availableQuantity) {}
}
