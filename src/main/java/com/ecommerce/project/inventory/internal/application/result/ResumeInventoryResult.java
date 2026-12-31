package com.ecommerce.project.inventory.internal.application.result;

import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;

public record ResumeInventoryResult(
        Long inventoryId,
        int totalQuantity,
        InventoryStatus status
) {
    public static ResumeInventoryResult from(final Inventory inventory) {
        return new ResumeInventoryResult(inventory.getId(), inventory.getTotalQuantity(), inventory.getStatus());
    }
}
