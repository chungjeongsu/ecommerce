package com.ecommerce.project.inventory.internal.application.result;

import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;

public record CreateInventoryResult(
        Long inventoryId,
        int totalQuantity,
        InventoryStatus status
) {
    public static CreateInventoryResult from(final Inventory inventory) {
        return new CreateInventoryResult(inventory.getId(), inventory.getTotalQuantity(), inventory.getStatus());
    }
}
