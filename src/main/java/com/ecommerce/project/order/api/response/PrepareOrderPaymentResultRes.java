package com.ecommerce.project.order.api.response;

public record PrepareOrderPaymentResultRes(Long orderId, long totalAmount, Status status) {
    public enum Status { READY, PAID, CANCELLED, EXPIRED }
}
