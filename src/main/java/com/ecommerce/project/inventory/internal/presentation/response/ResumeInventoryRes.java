package com.ecommerce.project.inventory.internal.presentation.response;

import com.ecommerce.project.inventory.internal.application.result.ResumeInventoryResult;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;

public record ResumeInventoryRes(
        Long inventoryId,
        int totalQuantity,
        InventoryStatus status
) {
    public static ResumeInventoryRes from(final ResumeInventoryResult result) {
        return new ResumeInventoryRes(result.inventoryId(), result.totalQuantity(), result.status());
    }
}
