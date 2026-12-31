package com.ecommerce.project.inventory.internal.persist;

import com.ecommerce.project.inventory.internal.domain.Inventory;
import java.util.Collection;
import java.util.List;

public interface InventoryLockRepository {

    List<Inventory> findAllByOrderIdForUpdateOrderById(final Long orderId);

    List<Inventory> findAllByVariantIdInForUpdateOrderById(final Collection<Long> variantIds);
}
