package com.ecommerce.project.payment.internal.presentation.controller;

import com.ecommerce.project.payment.internal.application.command.RetryPaymentCommand;
import com.ecommerce.project.payment.internal.application.usecase.RetryPaymentUseCase;
import com.ecommerce.project.payment.internal.presentation.request.RetryPaymentReq;
import com.ecommerce.project.payment.internal.presentation.response.RetryPaymentRes;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class RetryPaymentController {
    private final RetryPaymentUseCase useCase;

    @PostMapping("/payments/{paymentId}/retry")
    @ResponseStatus(HttpStatus.CREATED)
    public RetryPaymentRes retry(@PathVariable Long paymentId, @Valid @RequestBody RetryPaymentReq request) {
        var result = useCase.execute(new RetryPaymentCommand(request.buyerId(), paymentId));
        return new RetryPaymentRes(result.paymentId(), result.pgOrderId(), result.amount(), result.expiresAt());
    }
}
