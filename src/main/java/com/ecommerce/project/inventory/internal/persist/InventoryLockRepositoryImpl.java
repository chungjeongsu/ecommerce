package com.ecommerce.project.inventory.internal.persist;

import com.ecommerce.project.inventory.internal.domain.Inventory;
import jakarta.persistence.EntityManager;
import jakarta.persistence.FlushModeType;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import org.hibernate.FlushMode;
import org.hibernate.Session;
import org.hibernate.query.NativeQuery;

public class InventoryLockRepositoryImpl implements InventoryLockRepository {
    private final EntityManager entityManager;

    public InventoryLockRepositoryImpl(final EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Inventory> findAllByOrderIdForUpdateOrderById(final Long orderId) {
        List<Long> inventoryIds = entityManager.createQuery("""
                select distinct r.inventory.id
                from InventoryReservation r
                where r.orderId = :orderId
                """, Long.class)
                .setParameter("orderId", orderId)
                .setFlushMode(FlushModeType.COMMIT)
                .getResultList();
        return lockAndLoad(inventoryIds);
    }

    @Override
    public List<Inventory> findAllByVariantIdInForUpdateOrderById(final Collection<Long> variantIds) {
        if (variantIds.isEmpty()) {
            return List.of();
        }
        List<Long> inventoryIds = entityManager.createQuery("""
                select i.id
                from Inventory i
                where i.variantId in :variantIds
                """, Long.class)
                .setParameter("variantIds", variantIds)
                .setFlushMode(FlushModeType.COMMIT)
                .getResultList();
        return lockAndLoad(inventoryIds);
    }

    private List<Inventory> lockAndLoad(final Collection<Long> inventoryIds) {
        List<Long> sortedInventoryIds = inventoryIds.stream().distinct().sorted().toList();
        if (sortedInventoryIds.isEmpty()) {
            return List.of();
        }
        lockInventoryRoots(sortedInventoryIds);
        flushPendingChanges();
        detachUnlockedInventories(sortedInventoryIds);
        List<Inventory> inventories = loadInventoriesWithLatestReservations(sortedInventoryIds);
        registerWriteLocks(inventories);
        return inventories;
    }

    private void lockInventoryRoots(final List<Long> sortedInventoryIds) {
        // No child query or automatic flush may precede acquisition of every root.
        for (Long inventoryId : sortedInventoryIds) {
            entityManager.createNativeQuery("""
                    select inventory_id from inventory where inventory_id = :id for update""", Long.class)
                    .setParameter("id", inventoryId)
                    .setFlushMode(FlushModeType.COMMIT)
                    .getSingleResult();
        }
    }

    private void flushPendingChanges() {
        // Flush caller changes only after all roots are held; keep other aggregates managed.
        if (entityManager.unwrap(Session.class).isDirty()) {
            entityManager.flush();
        }
    }

    private void detachUnlockedInventories(final List<Long> inventoryIds) {
        // A dirty caller must not prevent replacing an unlocked Inventory snapshot.
        for (Long inventoryId : inventoryIds) {
            Inventory inventory = entityManager.getReference(Inventory.class, inventoryId);
            if (entityManager.getLockMode(inventory) != LockModeType.PESSIMISTIC_WRITE) {
                entityManager.detach(inventory);
            }
        }
    }

    private List<Inventory> loadInventoriesWithLatestReservations(final List<Long> inventoryIds) {
        // Locking reads see committed reservations even with an outer REPEATABLE READ snapshot.
        NativeQuery<Inventory> query = entityManager.unwrap(Session.class).createNativeQuery("""
                select {i.*}, {r.*}
                from inventory i
                left join inventory_reservation r on r.inventory_id = i.inventory_id
                where i.inventory_id in (:ids)
                order by i.inventory_id asc
                for update
                """, Inventory.class);
        query.addEntity("i", Inventory.class);
        query.addJoin("r", "i.reservations");
        query.setParameterList("ids", inventoryIds);
        query.setHibernateFlushMode(FlushMode.MANUAL);
        return query.getResultList().stream().distinct().toList();
    }

    private void registerWriteLocks(final List<Inventory> inventories) {
        inventories.forEach(inventory -> entityManager.lock(inventory, LockModeType.PESSIMISTIC_WRITE));
    }
}
