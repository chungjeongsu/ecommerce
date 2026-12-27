package com.ecommerce.project.payment.internal.presentation.controller;

import com.ecommerce.project.payment.internal.application.command.CreatePaymentCommand;
import com.ecommerce.project.payment.internal.application.usecase.CreatePaymentUseCase;
import com.ecommerce.project.payment.internal.presentation.request.CreatePaymentReq;
import com.ecommerce.project.payment.internal.presentation.response.CreatePaymentRes;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/payments")
@RequiredArgsConstructor
public class CreatePaymentController {
    private final CreatePaymentUseCase useCase;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreatePaymentRes create(@Valid @RequestBody CreatePaymentReq request) {
        var result = useCase.execute(new CreatePaymentCommand(request.buyerId(), request.orderId(), request.amount()));
        return new CreatePaymentRes(result.paymentId(), result.orderId(), result.amount(), result.status(),
                result.pgOrderId(), result.expiresAt());
    }
}
