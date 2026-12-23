package com.ecommerce.project.inventory.api.response;

import java.util.List;

public record ReserveInventoryRes(boolean reserved, List<Shortage> shortages) {
    public ReserveInventoryRes {
        shortages = List.copyOf(shortages);
    }

    public record Shortage(Long variantId, int requestedQuantity, int availableQuantity) {
    }
}
