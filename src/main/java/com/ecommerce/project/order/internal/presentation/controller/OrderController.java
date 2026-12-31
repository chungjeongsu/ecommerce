package com.ecommerce.project.order.internal.presentation.controller;

import com.ecommerce.project.order.internal.application.command.CancelOrderCommand;
import com.ecommerce.project.order.internal.application.command.CreateOrderCommand;
import com.ecommerce.project.order.internal.application.result.CancelOrderResult;
import com.ecommerce.project.order.internal.application.result.CreateOrderFailureResult;
import com.ecommerce.project.order.internal.application.result.CreateOrderResult;
import com.ecommerce.project.order.internal.application.result.CreateOrderSuccessResult;
import com.ecommerce.project.order.internal.application.usecase.CancelOrderUseCase;
import com.ecommerce.project.order.internal.application.usecase.CreateOrderUseCase;
import com.ecommerce.project.order.internal.presentation.request.CancelOrderReq;
import com.ecommerce.project.order.internal.presentation.request.CreateOrderReq;
import com.ecommerce.project.order.internal.presentation.response.CancelOrderRes;
import com.ecommerce.project.order.internal.presentation.response.CreateOrderFailureRes;
import com.ecommerce.project.order.internal.presentation.response.CreateOrderRes;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class OrderController {

    private final CreateOrderUseCase createOrderUseCase;
    private final CancelOrderUseCase cancelOrderUseCase;

    @PostMapping("/orders/{orderCode}/cancel")
    public ResponseEntity<CancelOrderRes> cancel(
            @PathVariable
            final UUID orderCode,
            @Valid
            @RequestBody
            final CancelOrderReq request
    ) {
        CancelOrderCommand command = request.toCommand(orderCode);
        CancelOrderResult result = cancelOrderUseCase.execute(command);
        return ResponseEntity.ok(CancelOrderRes.from(result));
    }

    @PostMapping("/orders")
    public ResponseEntity<?> create(
            @Valid
            @RequestBody
            final CreateOrderReq request
    ) {
        CreateOrderCommand command = request.toCommand();
        CreateOrderResult result = createOrderUseCase.execute(command);
        if (result instanceof CreateOrderSuccessResult success) {
            return ResponseEntity.status(HttpStatus.CREATED).body(CreateOrderRes.from(success));
        }

        CreateOrderFailureResult failure = (CreateOrderFailureResult) result;
        return ResponseEntity.status(HttpStatus.CONFLICT).body(CreateOrderFailureRes.from(failure));
    }
}
