package com.ecommerce.project.inventory.internal.application.result;

import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;

public record UpdateInventoryResult(
        Long inventoryId,
        int totalQuantity,
        InventoryStatus status
) {
    public static UpdateInventoryResult from(final Inventory inventory) {
        return new UpdateInventoryResult(inventory.getId(), inventory.getTotalQuantity(), inventory.getStatus());
    }
}
