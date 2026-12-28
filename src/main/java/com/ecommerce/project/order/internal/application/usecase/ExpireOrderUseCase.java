package com.ecommerce.project.order.internal.application.usecase;

import com.ecommerce.project.order.internal.application.command.ExpireOrderCommand;
import com.ecommerce.project.order.internal.application.result.ExpireOrderResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public interface ExpireOrderUseCase {
    ExpireOrderResult execute(@NotNull @Valid ExpireOrderCommand command);
}
