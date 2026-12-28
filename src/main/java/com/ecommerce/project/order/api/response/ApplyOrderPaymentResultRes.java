package com.ecommerce.project.order.api.response;

public record ApplyOrderPaymentResultRes(Long orderId, Status status, boolean changed) {
    public enum Status { PAID, CANCELLED, EXPIRED }
}
