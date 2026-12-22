package com.ecommerce.project.inventory.internal.application.usecase;

import com.ecommerce.project.inventory.internal.application.command.CreateInventoryCommand;
import com.ecommerce.project.inventory.internal.application.result.CreateInventoryResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public interface CreateInventoryUseCase {
    CreateInventoryResult execute(@NotNull @Valid CreateInventoryCommand command);
}
