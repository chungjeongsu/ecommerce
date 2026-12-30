package com.ecommerce.project.product.internal.persist;

import com.ecommerce.project.product.internal.domain.Product;
import java.util.Optional;

public interface ProductLockRepository {
    Optional<Product> findForChange(Long productId);
}
