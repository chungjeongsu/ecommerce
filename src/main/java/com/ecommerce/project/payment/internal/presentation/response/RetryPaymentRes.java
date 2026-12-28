package com.ecommerce.project.payment.internal.presentation.response;

import java.time.LocalDateTime;

public record RetryPaymentRes(Long paymentId, String pgOrderId, long amount, LocalDateTime expiresAt) {}
