package com.ecommerce.project.order.api.response;

public record ExpireOrderByPaymentRes(Long orderId, PaymentOrderStatus status) {}
