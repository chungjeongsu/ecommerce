package com.ecommerce.project.inventory.api.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ConfirmInventoryReservationReq(@NotNull @Positive Long orderId) {
}
