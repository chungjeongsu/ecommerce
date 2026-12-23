package com.ecommerce.project.inventory.internal.application.usecase;

import com.ecommerce.project.inventory.internal.application.command.ReserveInventoryCommand;
import com.ecommerce.project.inventory.internal.application.result.ReserveInventoryResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public interface ReserveInventoryUseCase {
    ReserveInventoryResult execute(@NotNull @Valid ReserveInventoryCommand command);
}
