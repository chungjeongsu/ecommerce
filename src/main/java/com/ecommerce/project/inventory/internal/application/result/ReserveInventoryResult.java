package com.ecommerce.project.inventory.internal.application.result;

import java.util.List;

public record ReserveInventoryResult(
        boolean reserved,
        List<Shortage> shortages
) {
    public ReserveInventoryResult {
        shortages = List.copyOf(shortages);
    }

    public record Shortage(
            Long variantId,
            int requestedQuantity,
            int availableQuantity
    ) {
    }
}
