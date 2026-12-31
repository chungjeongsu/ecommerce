package com.ecommerce.project.inventory.internal.presentation.response;

import com.ecommerce.project.inventory.internal.application.result.CreateInventoryResult;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;

public record CreateInventoryRes(
        Long inventoryId,
        int totalQuantity,
        InventoryStatus status
) {
    public static CreateInventoryRes from(final CreateInventoryResult result) {
        return new CreateInventoryRes(result.inventoryId(), result.totalQuantity(), result.status());
    }
}
