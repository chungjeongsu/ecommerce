package com.ecommerce.project.payment.internal.persist;

import com.ecommerce.project.payment.internal.domain.Payment;
import java.util.Optional;
import java.util.List;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Payment> findAllByOrderIdOrderByIdAsc(Long orderId);

    Optional<Payment> findByPgPaymentKey(String pgPaymentKey);
}
