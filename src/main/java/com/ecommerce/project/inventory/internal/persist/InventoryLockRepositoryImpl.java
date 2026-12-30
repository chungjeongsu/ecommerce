package com.ecommerce.project.inventory.internal.persist;

import com.ecommerce.project.inventory.internal.domain.Inventory;
import jakarta.persistence.EntityManager;
import java.util.Collection;
import java.util.List;
import org.hibernate.Session;
import org.hibernate.FlushMode;
import org.hibernate.query.NativeQuery;

public class InventoryLockRepositoryImpl implements InventoryLockRepository {
    private final EntityManager entityManager;

    public InventoryLockRepositoryImpl(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Inventory> findAllByOrderIdForUpdateOrderById(Long orderId) {
        var ids = entityManager.createQuery(
                "select distinct r.inventory.id from InventoryReservation r where r.orderId = :orderId", Long.class)
                .setParameter("orderId", orderId).setFlushMode(jakarta.persistence.FlushModeType.COMMIT).getResultList();
        return lockAndLoad(ids);
    }

    @Override
    public List<Inventory> findAllByVariantIdInForUpdateOrderById(Collection<Long> variantIds) {
        if (variantIds.isEmpty()) return List.of();
        var ids = entityManager.createQuery(
                "select i.id from Inventory i where i.variantId in :variantIds", Long.class)
                .setParameter("variantIds", variantIds).setFlushMode(jakarta.persistence.FlushModeType.COMMIT).getResultList();
        return lockAndLoad(ids);
    }

    private List<Inventory> lockAndLoad(Collection<Long> inventoryIds) {
        var ids = inventoryIds.stream().distinct().sorted().toList();
        // No child query or automatic flush may precede acquisition of every root.
        for (Long id : ids) {
            entityManager.createNativeQuery("select inventory_id from inventory where inventory_id = :id for update", Long.class)
                    .setParameter("id", id).setFlushMode(jakarta.persistence.FlushModeType.COMMIT).getSingleResult();
        }
        if (ids.isEmpty()) return List.of();
        // Flush caller changes only after all roots are held; keep other aggregates managed.
        // Whether the caller was dirty must not prevent replacing an unlocked Inventory snapshot.
        if (entityManager.unwrap(Session.class).isDirty()) entityManager.flush();
        for (Long id : ids) {
            Inventory root = entityManager.getReference(Inventory.class, id);
            if (entityManager.getLockMode(root) != jakarta.persistence.LockModeType.PESSIMISTIC_WRITE) {
                entityManager.detach(root);
            }
        }
        // Locking reads see committed reservations even with an outer REPEATABLE READ snapshot.
        NativeQuery<Inventory> query = entityManager.unwrap(Session.class).createNativeQuery(
                "select {i.*}, {r.*} from inventory i left join inventory_reservation r "
                        + "on r.inventory_id = i.inventory_id where i.inventory_id in (:ids) "
                        + "order by i.inventory_id asc for update", Inventory.class);
        query.addEntity("i", Inventory.class);
        query.addJoin("r", "i.reservations");
        query.setParameterList("ids", ids);
        query.setHibernateFlushMode(FlushMode.MANUAL);
        var inventories = query.getResultList().stream().distinct().toList();
        inventories.forEach(root -> entityManager.lock(root, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE));
        return inventories;
    }
}
