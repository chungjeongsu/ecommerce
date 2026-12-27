package com.ecommerce.project.order.api.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDateTime;

public record ExpireOrderByPaymentReq(@NotNull @Positive Long orderId, @NotNull LocalDateTime currentTime) {}
