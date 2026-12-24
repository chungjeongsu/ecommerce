package com.ecommerce.project.inventory.internal.application;

import com.ecommerce.project.inventory.api.StartClosingInventoryApi;
import com.ecommerce.project.inventory.api.request.StartClosingInventoryReq;
import com.ecommerce.project.inventory.api.response.StartClosingInventoryRes;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

@Service
@RequiredArgsConstructor
public class StartClosingInventoryApiImpl implements StartClosingInventoryApi {
    private final InventoryRepository inventoryRepository;

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StartClosingInventoryRes execute(final StartClosingInventoryReq request) {
        if (request == null || request.variantId() == null || request.variantId() <= 0) {
            throw new IllegalArgumentException("Variant ID가 올바르지 않습니다.");
        }
        Inventory inventory = inventoryRepository.findByVariantIdForUpdate(request.variantId()).orElse(null);
        if (inventory == null) {
            return new StartClosingInventoryRes(false);
        }
        if (inventory.getStatus() == InventoryStatus.ACTIVE) {
            inventory.startClosingAndCloseIfFinished();
            inventoryRepository.saveAndFlush(inventory);
        }
        return new StartClosingInventoryRes(true);
    }
}
