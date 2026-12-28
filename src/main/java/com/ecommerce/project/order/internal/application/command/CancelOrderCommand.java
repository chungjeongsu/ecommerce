package com.ecommerce.project.order.internal.application.command;

import java.util.UUID;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CancelOrderCommand(@NotNull @Positive Long buyerId, @NotNull UUID orderCode) {}
