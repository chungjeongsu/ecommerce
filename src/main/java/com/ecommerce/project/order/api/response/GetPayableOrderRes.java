package com.ecommerce.project.order.api.response;
import java.time.LocalDateTime;
import java.util.UUID;
public record GetPayableOrderRes(Long orderId, UUID orderCode, long totalAmount, LocalDateTime expiresAt, boolean reservationCompleted) {}
