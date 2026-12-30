package com.ecommerce.project.payment.internal.persist;

import com.ecommerce.project.payment.internal.domain.Payment;
import jakarta.persistence.*;
import java.util.*;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class PaymentLockRepositoryImpl implements PaymentLockRepository {
    private final EntityManager entityManager;

    public List<Payment> findAllByOrderIdOrderByIdAsc(Long orderId) { return findByOrderIdOrderByIdAsc(orderId); }

    public List<Payment> findByOrderIdOrderByIdAsc(Long orderId) {
        // The caller holds Order, so no cooperating writer can add history now.
        // A locking read uses the latest committed version even if the caller has
        // an older RR snapshot. The forced (order_id, payment_id) range walks only
        // this order in root ID order, without filesort or another pool connection.
        var ids = new ArrayList<Long>();
        long previous = 0;
        while (true) {
            var next = entityManager.createNativeQuery(
                    "select payment_id from payment force index (idx_payment_order_id) "
                    + "where order_id = :orderId and payment_id > :previous "
                    + "order by payment_id asc limit 1 for update", Long.class)
                    .setParameter("orderId", orderId).setParameter("previous", previous)
                    .setFlushMode(FlushModeType.COMMIT).getResultList();
            if (next.isEmpty()) break;
            previous = (Long) next.getFirst();
            ids.add(previous);
        }
        var result = new java.util.ArrayList<Payment>();
        for (Long id : ids) {
            entityManager.createNativeQuery("select payment_id from payment where payment_id = :id for update", Long.class)
                    .setParameter("id", id).setFlushMode(jakarta.persistence.FlushModeType.COMMIT).getSingleResult();
            var root = (Payment) entityManager.createNativeQuery("select * from payment where payment_id = :id for update", Payment.class)
                    .setParameter("id", id).setFlushMode(FlushModeType.COMMIT).getSingleResult();
            if (entityManager.getLockMode(root) != LockModeType.PESSIMISTIC_WRITE) {
                var pending = captureChanges(root);
                entityManager.refresh(root, LockModeType.PESSIMISTIC_WRITE);
                pending.run();
            }
            result.add(root);
        }
        return result;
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
