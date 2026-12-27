package com.ecommerce.project.payment.internal.application.usecase;

import com.ecommerce.project.payment.internal.application.command.ApprovePaymentCommand;
import com.ecommerce.project.payment.internal.application.result.ApprovePaymentResult;

public interface ApprovePaymentUseCase {
    ApprovePaymentResult execute(ApprovePaymentCommand command);
}
