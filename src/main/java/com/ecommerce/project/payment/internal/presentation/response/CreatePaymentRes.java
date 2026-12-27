package com.ecommerce.project.payment.internal.presentation.response;

import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import java.time.LocalDateTime;

public record CreatePaymentRes(Long paymentId, Long orderId, long amount, PaymentStatus status,
                               String pgOrderId, LocalDateTime expiresAt) {}
