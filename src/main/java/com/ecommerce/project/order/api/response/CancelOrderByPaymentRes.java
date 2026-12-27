package com.ecommerce.project.order.api.response;

public record CancelOrderByPaymentRes(Long orderId, PaymentOrderStatus status) {}
