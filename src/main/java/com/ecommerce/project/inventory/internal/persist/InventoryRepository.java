package com.ecommerce.project.inventory.internal.persist;

import com.ecommerce.project.inventory.internal.domain.Inventory;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InventoryRepository extends JpaRepository<Inventory, Long>, InventoryLockRepository {

    Optional<Inventory> findByVariantId(final Long variantId);

    default Optional<Inventory> findByVariantIdForUpdate(final Long variantId) {
        return findAllByVariantIdInForUpdateOrderById(List.of(variantId)).stream().findFirst();
    }

}
