package com.ecommerce.project.inventory.internal.presentation.response;

import com.ecommerce.project.inventory.internal.application.result.UpdateInventoryResult;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;

public record UpdateInventoryRes(
        Long inventoryId,
        int totalQuantity,
        InventoryStatus status
) {
    public static UpdateInventoryRes from(final UpdateInventoryResult result) {
        return new UpdateInventoryRes(result.inventoryId(), result.totalQuantity(), result.status());
    }
}
