package com.ecommerce.project.inventory.internal.exception;

import com.ecommerce.project.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum InventoryErrorCode implements ErrorCode {
    SELLER_NOT_AUTHORIZED(HttpStatus.FORBIDDEN, "활성 판매자만 재고를 생성하거나 변경할 수 있습니다."),
    VARIANT_OWNER_MISMATCH(HttpStatus.FORBIDDEN, "Variant 소유자만 재고를 생성하거나 변경할 수 있습니다."),
    INVENTORY_ALREADY_EXISTS(HttpStatus.CONFLICT, "Variant의 재고가 이미 존재합니다."),
    INVENTORY_NOT_FOUND(HttpStatus.NOT_FOUND, "Variant의 재고를 찾을 수 없습니다."),
    DUPLICATE_INVENTORY_RESERVATION(HttpStatus.CONFLICT, "동일한 주문의 재고는 중복 예약할 수 없습니다."),
    INVENTORY_NOT_ACTIVE(HttpStatus.CONFLICT, "활성 상태의 재고만 변경하거나 예약할 수 있습니다."),
    INVENTORY_NOT_CLOSED(HttpStatus.CONFLICT, "종료된 재고만 재개할 수 있습니다."),
    VARIANT_NOT_ACTIVE(HttpStatus.CONFLICT, "활성 Variant만 재고를 재개할 수 있습니다."),
    RESERVATION_NOT_FOUND(HttpStatus.NOT_FOUND, "주문의 재고 예약을 찾을 수 없습니다."),
    RESERVATION_ALREADY_FINISHED(HttpStatus.CONFLICT, "이미 종료된 재고 예약입니다."),
    INVENTORY_QUANTITY_CHANGE_NOT_ALLOWED(HttpStatus.CONFLICT, "마감 중인 재고의 수량은 정정할 수 없습니다."),
    ALLOCATED_QUANTITY_EXCEEDED(HttpStatus.CONFLICT, "총 재고 수량은 배정 수량보다 적을 수 없습니다.");

    private final HttpStatus status;
    private final String message;
}
