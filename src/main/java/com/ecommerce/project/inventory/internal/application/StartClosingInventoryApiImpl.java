package com.ecommerce.project.inventory.internal.application;

import com.ecommerce.project.inventory.api.StartClosingInventoryApi;
import com.ecommerce.project.inventory.api.request.StartClosingInventoryReq;
import com.ecommerce.project.inventory.api.response.StartClosingInventoryRes;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class StartClosingInventoryApiImpl implements StartClosingInventoryApi {

    private final InventoryRepository inventoryRepository;

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StartClosingInventoryRes execute(final StartClosingInventoryReq request) {
        if (request == null) {
            throw new IllegalArgumentException("마감 요청은 필수입니다.");
        }
        List<Inventory> inventories = inventoryRepository.findAllByVariantIdInForUpdateOrderById(request.variantIds());
        closeActiveInventories(inventories);
        return new StartClosingInventoryRes(!inventories.isEmpty());
    }

    private void closeActiveInventories(final List<Inventory> inventories) {
        boolean changed = false;
        for (Inventory inventory : inventories) {
            if (inventory.getStatus() == InventoryStatus.ACTIVE) {
                inventory.startClosingAndCloseIfFinished();
                changed = true;
            }
        }
        if (changed) {
            inventoryRepository.saveAllAndFlush(inventories);
        }
    }
}
