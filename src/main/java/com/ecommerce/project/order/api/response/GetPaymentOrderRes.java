package com.ecommerce.project.order.api.response;

import java.time.LocalDateTime;
import java.util.List;

public record GetPaymentOrderRes(Long orderId, Long buyerId, long totalAmount,
        LocalDateTime expiresAt, PaymentOrderStatus status, List<Item> items) {
    public GetPaymentOrderRes { items = List.copyOf(items); }
    public record Item(Long orderItemId, Long variantId, int quantity) {}
}
