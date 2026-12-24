package com.ecommerce.project.inventory.internal.persist;

import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryReservation;
import jakarta.persistence.EntityManager;
import java.util.Collection;
import java.util.List;
import org.hibernate.Session;
import org.hibernate.query.NativeQuery;

public class InventoryLockRepositoryImpl implements InventoryLockRepository {
    private final EntityManager entityManager;

    public InventoryLockRepositoryImpl(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<Inventory> findAllByOrderIdForUpdateOrderById(Long orderId) {
        NativeQuery<Inventory> query = entityManager.unwrap(Session.class).createNativeQuery(
                "select {i.*}, {r.*} from inventory i left join inventory_reservation r "
                        + "on r.inventory_id = i.inventory_id where i.inventory_id in "
                        + "(select inventory_id from inventory_reservation where order_id = :orderId) "
                        + "order by i.inventory_id asc for update", Inventory.class);
        query.addEntity("i", Inventory.class);
        query.addJoin("r", "i.reservations");
        query.addSynchronizedEntityClass(Inventory.class);
        query.addSynchronizedEntityClass(InventoryReservation.class);
        query.setParameter("orderId", orderId);
        return query.getResultList().stream().distinct().toList();
    }

    @Override
    public List<Inventory> findAllByVariantIdInForUpdateOrderById(Collection<Long> variantIds) {
        if (variantIds.isEmpty()) {
            return List.of();
        }
        NativeQuery<Inventory> query = entityManager.unwrap(Session.class).createNativeQuery(
                "select {i.*}, {r.*} from inventory i left join inventory_reservation r "
                        + "on r.inventory_id = i.inventory_id where i.variant_id in (:variantIds) "
                        + "order by i.inventory_id asc for update", Inventory.class);
        query.addEntity("i", Inventory.class);
        query.addJoin("r", "i.reservations");
        query.addSynchronizedEntityClass(Inventory.class);
        query.addSynchronizedEntityClass(InventoryReservation.class);
        query.setParameterList("variantIds", variantIds);
        return query.getResultList().stream().distinct().toList();
    }
}
