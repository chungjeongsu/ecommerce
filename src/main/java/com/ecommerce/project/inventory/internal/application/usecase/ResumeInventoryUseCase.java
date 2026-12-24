package com.ecommerce.project.inventory.internal.application.usecase;

import com.ecommerce.project.inventory.internal.application.command.ResumeInventoryCommand;
import com.ecommerce.project.inventory.internal.application.result.ResumeInventoryResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public interface ResumeInventoryUseCase {
    ResumeInventoryResult execute(@NotNull @Valid ResumeInventoryCommand command);
}
