package com.ecommerce.project.order.api.response;

public record MarkOrderPaidRes(Long orderId, PaymentOrderStatus status) {}
