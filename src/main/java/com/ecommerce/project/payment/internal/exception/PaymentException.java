package com.ecommerce.project.payment.internal.exception;

import com.ecommerce.project.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum PaymentException implements ErrorCode {
    FORBIDDEN(HttpStatus.FORBIDDEN, "결제 권한이 없습니다."),
    CONFLICT(HttpStatus.CONFLICT, "결제를 생성할 수 없는 주문입니다."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "결제를 찾을 수 없습니다."),
    RESULT_MISMATCH(HttpStatus.CONFLICT, "결제 승인 결과가 저장된 결제 정보와 일치하지 않습니다."),
    STORAGE_CONFLICT(HttpStatus.CONFLICT, "결제 식별자를 저장할 수 없습니다.");
    private final HttpStatus status;
    private final String message;
}
