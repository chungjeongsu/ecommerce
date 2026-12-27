package com.ecommerce.project.payment.internal.application.usecase;

import com.ecommerce.project.payment.internal.application.command.CreatePaymentCommand;
import com.ecommerce.project.payment.internal.application.result.CreatePaymentResult;

public interface CreatePaymentUseCase {
    CreatePaymentResult execute(CreatePaymentCommand command);
}
