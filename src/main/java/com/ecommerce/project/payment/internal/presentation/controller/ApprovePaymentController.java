package com.ecommerce.project.payment.internal.presentation.controller;

import com.ecommerce.project.payment.internal.application.usecase.ApprovePaymentUseCase;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import com.ecommerce.project.payment.internal.presentation.request.ApprovePaymentReq;
import com.ecommerce.project.payment.internal.presentation.response.ApprovePaymentRes;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/payments")
@RequiredArgsConstructor
@Validated
public class ApprovePaymentController {
    private final ApprovePaymentUseCase useCase;
    @PostMapping("/{paymentId}/approve")
    public ResponseEntity<ApprovePaymentRes> approve(@PathVariable Long paymentId, @Valid @RequestBody ApprovePaymentReq request) {
        if (paymentId == null || paymentId <= 0) {
            throw new IllegalArgumentException("유효한 결제 ID가 필요합니다.");
        }
        var result = useCase.execute(request.toCommand(paymentId));
        int status = result.status() == PaymentStatus.IN_PROGRESS || result.status() == PaymentStatus.UNKNOWN ? 202 : 200;
        return ResponseEntity.status(status).body(ApprovePaymentRes.from(result));
    }
}
