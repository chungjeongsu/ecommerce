package com.ecommerce.project.order.internal.presentation.controller;
import com.ecommerce.project.order.internal.application.command.CreateOrderCommand;
import com.ecommerce.project.order.internal.application.command.CancelOrderCommand;
import com.ecommerce.project.order.internal.application.usecase.CancelOrderUseCase;
import com.ecommerce.project.order.internal.presentation.request.CancelOrderReq;
import java.util.UUID;
import com.ecommerce.project.order.internal.application.result.*;
import com.ecommerce.project.order.internal.application.usecase.CreateOrderUseCase;
import com.ecommerce.project.order.internal.presentation.request.CreateOrderReq;
import com.ecommerce.project.order.internal.presentation.response.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
@RestController @RequiredArgsConstructor
public class OrderController {
    private final CreateOrderUseCase useCase;
    private final CancelOrderUseCase cancelOrderUseCase;
    @PostMapping("/orders/{orderCode}/cancel") public ResponseEntity<CancelOrderRes> cancel(@PathVariable UUID orderCode, @Valid @RequestBody CancelOrderReq request) {
        var result = cancelOrderUseCase.execute(new CancelOrderCommand(request.buyerId(), orderCode));
        return ResponseEntity.ok(new CancelOrderRes(result.orderCode(), result.status().name()));
    }
    @PostMapping("/orders") public ResponseEntity<?> create(@Valid @RequestBody CreateOrderReq request) {
        var command = new CreateOrderCommand(request.buyerId(), request.items().stream().map(i -> new CreateOrderCommand.Item(i.variantId(), i.quantity(), i.expectedUnitPrice())).toList());
        var result = useCase.execute(command);
        if (result instanceof CreateOrderSuccessResult success) return ResponseEntity.status(HttpStatus.CREATED).body(new CreateOrderRes(success.orderCode()));
        var failure = (CreateOrderFailureResult) result;
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new CreateOrderFailureRes(failure.shortages().stream().map(s -> new CreateOrderFailureRes.Shortage(s.variantId(), s.displayName(), s.requestedQuantity(), s.availableQuantity())).toList()));
    }
}
