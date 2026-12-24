package com.ecommerce.project.inventory.internal.application.result;

import com.ecommerce.project.inventory.internal.domain.InventoryStatus;

public record ResumeInventoryResult(Long inventoryId, int totalQuantity, InventoryStatus status) { }
