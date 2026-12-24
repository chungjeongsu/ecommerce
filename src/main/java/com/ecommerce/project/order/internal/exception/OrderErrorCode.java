package com.ecommerce.project.order.internal.exception;
import com.ecommerce.project.global.exception.ErrorCode;
import org.springframework.http.HttpStatus;
public enum OrderErrorCode implements ErrorCode {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "주문 요청이 올바르지 않습니다."), BUYER_NOT_AUTHORIZED(HttpStatus.FORBIDDEN, "구매 권한이 없습니다.");
    private final HttpStatus status; private final String message;
    OrderErrorCode(HttpStatus status, String message) { this.status = status; this.message = message; }
    public HttpStatus getStatus() { return status; } public String getMessage() { return message; }
}
