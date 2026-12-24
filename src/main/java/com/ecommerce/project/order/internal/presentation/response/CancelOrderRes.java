package com.ecommerce.project.order.internal.presentation.response;

import java.util.UUID;

public record CancelOrderRes(UUID orderCode, String status) {}
