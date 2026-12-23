package com.ecommerce.project.inventory.internal.application.result;

import com.ecommerce.project.inventory.internal.domain.InventoryStatus;

public record UpdateInventoryResult(Long inventoryId, int totalQuantity, InventoryStatus status) {
}
