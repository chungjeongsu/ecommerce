package com.ecommerce.project.payment.internal.presentation.controller;

import com.ecommerce.project.payment.internal.application.result.ApprovePaymentResult;
import com.ecommerce.project.payment.internal.application.usecase.ApprovePaymentUseCase;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import com.ecommerce.project.payment.internal.presentation.request.ApprovePaymentReq;
import com.ecommerce.project.payment.internal.presentation.response.ApprovePaymentRes;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/payments")
@RequiredArgsConstructor
@Validated
public class ApprovePaymentController {

    private final ApprovePaymentUseCase approvePaymentUseCase;

    @PostMapping("/{paymentId}/approve")
    public ResponseEntity<ApprovePaymentRes> approve(
            @PathVariable final Long paymentId,
            @Valid @RequestBody final ApprovePaymentReq request
    ) {
        if (paymentId == null || paymentId <= 0) {
            throw new IllegalArgumentException("유효한 결제 ID가 필요합니다.");
        }
        ApprovePaymentResult result = approvePaymentUseCase.execute(request.toCommand(paymentId));
        ApprovePaymentRes response = ApprovePaymentRes.from(result);
        if (result.status() == PaymentStatus.IN_PROGRESS || result.status() == PaymentStatus.UNKNOWN) {
            return ResponseEntity.accepted().body(response);
        }
        return ResponseEntity.ok(response);
    }
}
