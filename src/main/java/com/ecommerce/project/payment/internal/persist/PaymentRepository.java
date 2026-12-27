package com.ecommerce.project.payment.internal.persist;

import com.ecommerce.project.payment.internal.domain.Payment;
import java.util.Optional;
import java.util.List;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    boolean existsByOrderIdAndStatus(Long orderId, PaymentStatus status);

    Optional<Payment> findByPgPaymentKey(String pgPaymentKey);

    @Query("select p.orderId from Payment p where p.id = :paymentId")
    Optional<Long> findOrderIdByPaymentId(@Param("paymentId") Long paymentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Payment> findByOrderIdOrderByIdAsc(Long orderId);
}
