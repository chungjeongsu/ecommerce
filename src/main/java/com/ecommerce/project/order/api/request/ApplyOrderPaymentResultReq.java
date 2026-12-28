package com.ecommerce.project.order.api.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.LocalDateTime;

public record ApplyOrderPaymentResultReq(@NotNull @Positive Long orderId, @NotNull Outcome outcome,
        @PositiveOrZero long amount, @NotNull LocalDateTime confirmedAt) {
    public enum Outcome { PAID, CANCELLED, EXPIRED }
}
