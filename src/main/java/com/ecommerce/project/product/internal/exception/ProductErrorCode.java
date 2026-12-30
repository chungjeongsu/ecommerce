package com.ecommerce.project.product.internal.exception;

import com.ecommerce.project.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ProductErrorCode implements ErrorCode {
    PRODUCT_DELETED(HttpStatus.CONFLICT, "삭제된 상품은 변경할 수 없습니다."),
    VARIANT_DELETED(HttpStatus.CONFLICT, "삭제된 Variant는 변경할 수 없습니다."),

    INVALID_ADD_OPTION_REQUEST(HttpStatus.BAD_REQUEST, "옵션 추가 요청이 올바르지 않습니다."),
    OPTION_CONFLICT(HttpStatus.CONFLICT, "옵션을 추가할 수 없습니다."),
    INVALID_RENAME_OPTION_REQUEST(HttpStatus.BAD_REQUEST, "옵션 이름 변경 요청이 올바르지 않습니다."),
    OPTION_NOT_FOUND(HttpStatus.NOT_FOUND, "옵션을 찾을 수 없습니다."),
    OPTION_NAME_DUPLICATED(HttpStatus.CONFLICT, "같은 상품에는 동일한 옵션명을 사용할 수 없습니다."),
    INVALID_ADD_OPTION_VALUE_REQUEST(HttpStatus.BAD_REQUEST, "옵션값 추가 요청이 올바르지 않습니다."),
    OPTION_VALUE_NAME_DUPLICATED(HttpStatus.CONFLICT, "같은 옵션에는 동일한 옵션값을 사용할 수 없습니다."),
    INVALID_RENAME_OPTION_VALUE_REQUEST(HttpStatus.BAD_REQUEST, "옵션값 이름 변경 요청이 올바르지 않습니다."),
    OPTION_VALUE_NOT_FOUND(HttpStatus.NOT_FOUND, "옵션값을 찾을 수 없습니다."),
    OPTION_VALUE_IN_USE(HttpStatus.CONFLICT, "Variant가 사용하는 옵션값은 변경할 수 없습니다."),
    INVALID_DELETE_OPTION_VALUE_REQUEST(HttpStatus.BAD_REQUEST, "옵션값 삭제 요청이 올바르지 않습니다."),
    LAST_OPTION_VALUE(HttpStatus.CONFLICT, "마지막 옵션값은 삭제할 수 없습니다."),
    INVALID_DELETE_OPTION_REQUEST(HttpStatus.BAD_REQUEST, "옵션 삭제 요청이 올바르지 않습니다."),
    OPTION_IN_USE(HttpStatus.CONFLICT, "Variant가 있는 상품의 옵션은 삭제할 수 없습니다."),
    VARIANT_COMBINATION_DUPLICATED(HttpStatus.CONFLICT, "동일한 옵션값 조합의 Variant가 이미 있습니다."),
    INVENTORY_CLOSING_FAILED(HttpStatus.CONFLICT, "Inventory를 마감할 수 없어 Variant를 중지할 수 없습니다."),
    INVALID_PRODUCT_STATUS_CHANGE_REQUEST(HttpStatus.BAD_REQUEST, "상품 상태 변경 요청이 올바르지 않습니다."),
    PRODUCT_STATUS_CHANGE_CONFLICT(HttpStatus.CONFLICT, "상품을 요청한 상태로 변경할 수 없습니다."),
    VARIANT_NOT_ORDERABLE(HttpStatus.CONFLICT, "판매 중인 상품의 활성 Variant만 주문할 수 있습니다."),
    INVALID_VARIANT_STATUS_CHANGE_REQUEST(HttpStatus.BAD_REQUEST, "Variant 상태 변경 요청이 올바르지 않습니다."),
    INVALID_UPDATE_REQUEST(HttpStatus.BAD_REQUEST, "상품 수정 요청이 올바르지 않습니다."),
    INVALID_VARIANT_PRICE_UPDATE_REQUEST(HttpStatus.BAD_REQUEST, "Variant 가격 변경 요청이 올바르지 않습니다."),
    PRODUCT_NOT_FOUND(HttpStatus.NOT_FOUND, "상품을 찾을 수 없습니다."),
    VARIANT_NOT_FOUND(HttpStatus.NOT_FOUND, "Variant를 찾을 수 없습니다."),
    SELLER_NOT_AUTHORIZED(HttpStatus.CONFLICT, "활성 판매자만 상품을 수정할 수 있습니다."),
    SELLER_NOT_AUTHORIZED_TO_CREATE(HttpStatus.CONFLICT, "활성 판매자만 상품을 등록할 수 있습니다."),
    PRODUCT_OWNER_MISMATCH(HttpStatus.CONFLICT, "상품 소유자만 상품을 수정할 수 있습니다."),
    PRODUCT_NAME_DUPLICATED(HttpStatus.CONFLICT, "같은 판매자는 동일한 상품명을 사용할 수 없습니다.");

    private final HttpStatus status;
    private final String message;
}
