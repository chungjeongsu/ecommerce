package com.ecommerce.project.order.internal.exception;

import com.ecommerce.project.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum OrderException implements ErrorCode {
    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "주문을 찾을 수 없습니다."),
    ORDER_STATE_CONFLICT(HttpStatus.CONFLICT, "주문 상태를 변경할 수 없습니다.");
    private final HttpStatus status;
    private final String message;
}
