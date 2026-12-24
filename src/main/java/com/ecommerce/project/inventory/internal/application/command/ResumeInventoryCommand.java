package com.ecommerce.project.inventory.internal.application.command;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ResumeInventoryCommand(@NotNull @Positive Long sellerId, @NotNull @Positive Long variantId) { }
