package com.ecommerce.project.order.internal.application.usecase;

import com.ecommerce.project.order.internal.application.command.CancelOrderCommand;
import com.ecommerce.project.order.internal.application.result.CancelOrderResult;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public interface CancelOrderUseCase {
    CancelOrderResult execute(@NotNull @Valid CancelOrderCommand command);
}
