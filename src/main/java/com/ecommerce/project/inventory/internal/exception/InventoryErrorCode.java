package com.ecommerce.project.inventory.internal.exception;

import com.ecommerce.project.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum InventoryErrorCode implements ErrorCode {
    SELLER_NOT_AUTHORIZED(HttpStatus.FORBIDDEN, "활성 판매자만 재고를 생성할 수 있습니다."),
    VARIANT_OWNER_MISMATCH(HttpStatus.FORBIDDEN, "Variant 소유자만 재고를 생성할 수 있습니다."),
    INVENTORY_ALREADY_EXISTS(HttpStatus.CONFLICT, "Variant의 재고가 이미 존재합니다.");

    private final HttpStatus status;
    private final String message;
}
