package com.ecommerce.project.payment.internal.application.usecase;
import com.ecommerce.project.payment.internal.application.command.ExpirePaymentCommand;
import com.ecommerce.project.payment.internal.application.result.ExpirePaymentResult;
public interface ExpirePaymentUseCase {
    ExpirePaymentResult execute(@jakarta.validation.constraints.NotNull @jakarta.validation.Valid ExpirePaymentCommand command);
}
