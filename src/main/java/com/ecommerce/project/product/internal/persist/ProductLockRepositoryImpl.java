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
            entityManager.refresh(product, LockModeType.PESSIMISTIC_WRITE);
            // A collection read may still use an older REPEATABLE READ snapshot.
            // Product owns soft deletion, so refresh each existing Variant after its root is locked.
            product.getVariants().forEach(variant -> entityManager.refresh(variant, LockModeType.PESSIMISTIC_WRITE));
        }
        return Optional.of(product);
    }
}
