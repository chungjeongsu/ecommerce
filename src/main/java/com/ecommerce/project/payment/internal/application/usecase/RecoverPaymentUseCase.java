package com.ecommerce.project.payment.internal.application.usecase;
import com.ecommerce.project.payment.internal.application.command.RecoverPaymentCommand;
import com.ecommerce.project.payment.internal.application.result.RecoverPaymentResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public interface RecoverPaymentUseCase {
    RecoverPaymentResult execute(@NotNull @Valid RecoverPaymentCommand command);
}
