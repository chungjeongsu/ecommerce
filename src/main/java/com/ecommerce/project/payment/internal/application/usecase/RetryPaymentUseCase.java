package com.ecommerce.project.payment.internal.application.usecase;

import com.ecommerce.project.payment.internal.application.command.RetryPaymentCommand;
import com.ecommerce.project.payment.internal.application.result.RetryPaymentResult;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public interface RetryPaymentUseCase {
    RetryPaymentResult execute(@NotNull @Valid RetryPaymentCommand command);
}
