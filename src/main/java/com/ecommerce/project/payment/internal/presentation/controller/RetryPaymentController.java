package com.ecommerce.project.payment.internal.presentation.controller;

import com.ecommerce.project.payment.internal.application.result.RetryPaymentResult;
import com.ecommerce.project.payment.internal.application.usecase.RetryPaymentUseCase;
import com.ecommerce.project.payment.internal.presentation.request.RetryPaymentReq;
import com.ecommerce.project.payment.internal.presentation.response.RetryPaymentRes;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class RetryPaymentController {

    private final RetryPaymentUseCase retryPaymentUseCase;

    @PostMapping("/payments/{paymentId}/retry")
    @ResponseStatus(HttpStatus.CREATED)
    public RetryPaymentRes retry(
            @PathVariable final Long paymentId,
            @Valid @RequestBody final RetryPaymentReq request
    ) {
        RetryPaymentResult result = retryPaymentUseCase.execute(request.toCommand(paymentId));
        return RetryPaymentRes.from(result);
    }
}
