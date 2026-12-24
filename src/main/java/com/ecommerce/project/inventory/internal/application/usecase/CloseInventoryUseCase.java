package com.ecommerce.project.inventory.internal.application.usecase;

import com.ecommerce.project.inventory.internal.application.command.CloseInventoryCommand;
import com.ecommerce.project.inventory.internal.application.result.CloseInventoryResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public interface CloseInventoryUseCase {
    CloseInventoryResult execute(@NotNull @Valid CloseInventoryCommand command);
}
