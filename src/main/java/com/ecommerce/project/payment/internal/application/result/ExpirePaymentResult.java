package com.ecommerce.project.payment.internal.application.result;

public record ExpirePaymentResult(Long paymentId, com.ecommerce.project.payment.internal.domain.PaymentStatus status) {}
