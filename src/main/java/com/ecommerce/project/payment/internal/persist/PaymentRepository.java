package com.ecommerce.project.payment.internal.persist;

import com.ecommerce.project.payment.internal.domain.Payment;
import java.util.Optional;
import java.util.List;
<<<<<<< HEAD
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
=======
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
>>>>>>> origin/main
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

<<<<<<< HEAD
    @Query("select p.id from Payment p where p.id > :afterId and (p.status = com.ecommerce.project.payment.internal.domain.PaymentStatus.UNKNOWN or (p.status = com.ecommerce.project.payment.internal.domain.PaymentStatus.IN_PROGRESS and coalesce(p.approvalStartedAt, p.createdAt) <= :cutoff)) order by p.id")
    List<Long> findRecoveryCandidates(@Param("afterId") Long afterId,
            @Param("cutoff") java.time.LocalDateTime cutoff, org.springframework.data.domain.Pageable pageable);

    @Query("select p.id from Payment p where p.id > :afterId and p.expiresAt <= :cutoff and p.status in (com.ecommerce.project.payment.internal.domain.PaymentStatus.READY, com.ecommerce.project.payment.internal.domain.PaymentStatus.IN_PROGRESS, com.ecommerce.project.payment.internal.domain.PaymentStatus.UNKNOWN) order by p.id")
    List<Long> findExpirationCandidates(@Param("afterId") Long afterId,
            @Param("cutoff") java.time.LocalDateTime cutoff, org.springframework.data.domain.Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    boolean existsByOrderIdAndStatus(Long orderId, PaymentStatus status);
=======
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Payment> findAllByOrderIdOrderByIdAsc(Long orderId);
>>>>>>> origin/main

    Optional<Payment> findByPgPaymentKey(String pgPaymentKey);

    @Query("select p.orderId from Payment p where p.id = :paymentId")
    Optional<Long> findOrderIdByPaymentId(@Param("paymentId") Long paymentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Payment> findByOrderIdOrderByIdAsc(Long orderId);
}
