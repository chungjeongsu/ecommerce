package com.ecommerce.project.inventory.internal.presentation.request;

import com.ecommerce.project.inventory.internal.application.command.CloseInventoryCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

public record CloseInventoryReq(@NotNull @Positive Long sellerId, @NotNull @Pattern(regexp = "CLOSING|ACTIVE") String status) {
    public CloseInventoryCommand toCommand(final Long variantId) {
        return new CloseInventoryCommand(sellerId, variantId);
    }
}
