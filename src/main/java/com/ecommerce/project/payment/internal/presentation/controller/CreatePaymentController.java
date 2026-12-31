package com.ecommerce.project.payment.internal.presentation.controller;

import com.ecommerce.project.payment.internal.application.result.CreatePaymentResult;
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

    private final CreatePaymentUseCase createPaymentUseCase;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreatePaymentRes create(@Valid @RequestBody final CreatePaymentReq request) {
        CreatePaymentResult result = createPaymentUseCase.execute(request.toCommand());
        return CreatePaymentRes.from(result);
    }
}
