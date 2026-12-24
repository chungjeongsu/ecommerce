package com.ecommerce.project.order.internal.persist;

import com.ecommerce.project.order.internal.domain.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select o from Order o where o.id = :id")
    Optional<Order> findLockedById(@org.springframework.data.repository.query.Param("id") Long id);

    @org.springframework.data.jpa.repository.Query("select o.id from Order o where o.status = com.ecommerce.project.order.internal.domain.OrderStatus.READY and o.expiresAt <= :currentTime order by o.expiresAt asc, o.id asc")
    List<Long> findExpiredCandidateIds(@org.springframework.data.repository.query.Param("currentTime") LocalDateTime currentTime);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Order> findByOrderCode(UUID orderCode);
}
