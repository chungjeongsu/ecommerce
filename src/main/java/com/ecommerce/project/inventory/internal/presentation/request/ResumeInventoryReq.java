package com.ecommerce.project.inventory.internal.presentation.request;

import com.ecommerce.project.inventory.internal.application.command.ResumeInventoryCommand;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ResumeInventoryReq(
        @NotNull
        @Positive
        Long sellerId
) {
    public ResumeInventoryCommand toCommand(final Long variantId) {
        return new ResumeInventoryCommand(sellerId, variantId);
    }
}
