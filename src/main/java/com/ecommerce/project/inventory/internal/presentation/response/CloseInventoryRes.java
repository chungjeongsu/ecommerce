package com.ecommerce.project.inventory.internal.presentation.response;

import com.ecommerce.project.inventory.internal.application.result.CloseInventoryResult;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;

public record CloseInventoryRes(
        Long inventoryId,
        int totalQuantity,
        InventoryStatus status
) {
    public static CloseInventoryRes from(final CloseInventoryResult result) {
        return new CloseInventoryRes(result.inventoryId(), result.totalQuantity(), result.status());
    }
}
