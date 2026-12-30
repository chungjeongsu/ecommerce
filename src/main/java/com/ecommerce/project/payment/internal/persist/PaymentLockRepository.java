package com.ecommerce.project.payment.internal.persist;

import com.ecommerce.project.payment.internal.domain.Payment;
import java.util.*;

public interface PaymentLockRepository {
    List<Payment> findAllByOrderIdOrderByIdAsc(Long orderId);
    List<Payment> findByOrderIdOrderByIdAsc(Long orderId);
}
