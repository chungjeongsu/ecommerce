package com.ecommerce.project.order.internal.exception;
import com.ecommerce.project.global.exception.ErrorCode;
import org.springframework.http.HttpStatus;
public enum OrderErrorCode implements ErrorCode {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "주문 요청이 올바르지 않습니다."), BUYER_NOT_AUTHORIZED(HttpStatus.FORBIDDEN, "구매 권한이 없습니다."),
    ITEM_NOT_ORDERABLE(HttpStatus.CONFLICT, "삭제된 상품은 주문할 수 없습니다."),
    PRICE_CHANGED(HttpStatus.CONFLICT, "상품 가격이 변경되었습니다."),
    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "주문을 찾을 수 없습니다."),
    ORDER_NOT_OWNED(HttpStatus.FORBIDDEN, "본인의 주문이 아닙니다."),
    ORDER_CANNOT_CANCEL(HttpStatus.CONFLICT, "주문을 취소할 수 없습니다."),
    PAYMENT_AMOUNT_MISMATCH(HttpStatus.CONFLICT, "결제 금액이 주문 총액과 일치하지 않습니다."),
    PAYMENT_RESULT_CONFLICT(HttpStatus.CONFLICT, "주문 상태와 결제 결과가 충돌합니다."),
    ORDER_NOT_PAYABLE(HttpStatus.CONFLICT, "결제할 수 없는 주문입니다.");
    private final HttpStatus status; private final String message;
    OrderErrorCode(HttpStatus status, String message) { this.status = status; this.message = message; }
    public HttpStatus getStatus() { return status; } public String getMessage() { return message; }
}
