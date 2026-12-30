package com.ecommerce.project.order.internal.persist;

import com.ecommerce.project.order.internal.domain.Order;
import jakarta.persistence.*;
import java.util.*;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class OrderLockRepositoryImpl implements OrderLockRepository {
    private final EntityManager entityManager;

    public Optional<Order> findByIdForUpdate(Long id) { return findLockedById(id); }

    public Optional<Order> findLockedById(Long id) {
        var ids = entityManager.createNativeQuery("select order_id from orders where order_id = :id for update", Long.class)
                .setParameter("id", id).setFlushMode(jakarta.persistence.FlushModeType.COMMIT).getResultList();
        if (ids.isEmpty()) return Optional.empty();
        var root = entityManager.find(Order.class, id);
        if (entityManager.getLockMode(root) != LockModeType.PESSIMISTIC_WRITE) {
            var pending = captureChanges(root);
            entityManager.refresh(root, LockModeType.PESSIMISTIC_WRITE);
            pending.run();
        }
        return Optional.of(root);
    }

    private Runnable captureChanges(final Object entity) {
        var session = entityManager.unwrap(org.hibernate.engine.spi.SessionImplementor.class);
        var entry = session.getPersistenceContext().getEntry(entity);
        var persister = entry.getPersister();
        Object[] values = persister.getValues(entity);
        int[] dirty = entry.getLoadedState() == null ? null
                : persister.findDirty(values, entry.getLoadedState(), entity, session);
        // Keep the refreshed database snapshot as the dirty-check baseline. Only caller
        // changes are reapplied, so untouched attributes retain their latest values.
        return () -> {
            if (dirty != null) {
                for (int index : dirty) {
                    if (!persister.getPropertyTypes()[index].isCollectionType()) {
                        persister.setPropertyValue(entity, index, values[index]);
                    }
                }
            }
        };
    }
}
