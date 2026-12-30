package com.ecommerce.project.product.internal.persist;

import com.ecommerce.project.product.internal.domain.Product;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class ProductLockRepositoryImpl implements ProductLockRepository {
    private final EntityManager entityManager;

    @Override
    public Optional<Product> findForChange(final Long productId) {
        Product product = entityManager.find(Product.class, productId);
        if (product == null) return Optional.empty();
        if (entityManager.getLockMode(product) != LockModeType.PESSIMISTIC_WRITE) {
            // Refresh is a current read, including when the caller already loaded a stale root.
            var pending = new java.util.ArrayList<Runnable>();
            pending.add(captureChanges(product));
            product.getVariants().forEach(variant -> pending.add(captureChanges(variant)));
            entityManager.refresh(product, LockModeType.PESSIMISTIC_WRITE);
            // A collection read may still use an older REPEATABLE READ snapshot.
            // Product owns soft deletion, so refresh each existing Variant after its root is locked.
            product.getVariants().forEach(variant -> entityManager.refresh(variant, LockModeType.PESSIMISTIC_WRITE));
            pending.forEach(Runnable::run);
        }
        return Optional.of(product);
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
