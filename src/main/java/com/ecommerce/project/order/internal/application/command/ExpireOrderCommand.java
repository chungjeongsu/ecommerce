package com.ecommerce.project.order.internal.application.command;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDateTime;

public record ExpireOrderCommand(@NotNull @Positive Long orderId, @NotNull LocalDateTime currentTime) {}
