package com.ecommerce.project.inventory.internal.application.result;

import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;

public record CloseInventoryResult(
        Long inventoryId,
        int totalQuantity,
        InventoryStatus status
) {
    public static CloseInventoryResult from(final Inventory inventory) {
        return new CloseInventoryResult(inventory.getId(), inventory.getTotalQuantity(), inventory.getStatus());
    }
}
