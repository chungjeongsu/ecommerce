package com.ecommerce.project.global.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BusinessExceptionTest {

    @Test
    @DisplayName("BusinessException은 발생한 ErrorCode를 보존한다")
    void business_exception_keeps_error_code() {
        // when
        BusinessException exception = new BusinessException(ProductErrorCode.PRODUCT_NOT_FOUND);

        // then
        assertEquals(ProductErrorCode.PRODUCT_NOT_FOUND, exception.getErrorCode());
        assertEquals("상품을 찾을 수 없습니다.", exception.getMessage());
    }
}
