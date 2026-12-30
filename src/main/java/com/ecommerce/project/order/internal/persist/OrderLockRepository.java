package com.ecommerce.project.order.internal.persist;

import com.ecommerce.project.order.internal.domain.Order;
import java.util.*;

public interface OrderLockRepository {
    Optional<Order> findByIdForUpdate(Long id);
    Optional<Order> findLockedById(Long id);
}
