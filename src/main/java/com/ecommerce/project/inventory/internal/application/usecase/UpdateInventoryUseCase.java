package com.ecommerce.project.inventory.internal.application.usecase;

import com.ecommerce.project.inventory.internal.application.command.UpdateInventoryCommand;
import com.ecommerce.project.inventory.internal.application.result.UpdateInventoryResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public interface UpdateInventoryUseCase {
    UpdateInventoryResult execute(@NotNull @Valid UpdateInventoryCommand command);
}
