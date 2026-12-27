package com.ecommerce.project.order.api.response;

import java.time.LocalDateTime;

public record GetPaymentOrderRes(Long orderId, Long buyerId, long totalAmount, LocalDateTime expiresAt, PaymentOrderStatus status) {}
