package com.ecommerce.project.product.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.ChangeProductStatusCommand;
import com.ecommerce.project.product.internal.application.command.DeleteProductCommand;
import com.ecommerce.project.product.internal.application.result.ChangeProductStatusResult;
import com.ecommerce.project.product.internal.application.usecase.ChangeProductStatusUseCase;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DeleteProductUseCaseImplTest {
    @Mock private ChangeProductStatusUseCase changeProductStatusUseCase;
    @InjectMocks private DeleteProductUseCaseImpl useCase;

    @Test
    @DisplayName("상품 삭제 요청은 STOPPED 상태 변경 흐름을 사용한다")
    void delegates_to_stop_flow() {
        // given
        ChangeProductStatusCommand stop = new ChangeProductStatusCommand(1L, 10L, ProductStatus.STOPPED);
        when(changeProductStatusUseCase.execute(stop))
                .thenReturn(new ChangeProductStatusResult(10L, ProductStatus.STOPPED));

        // when
        var result = useCase.execute(new DeleteProductCommand(1L, 10L));

        // then
        assertEquals(ProductStatus.STOPPED, result.status());
        verify(changeProductStatusUseCase).execute(stop);
    }

    @Test
    @DisplayName("상품 소유권 오류를 그대로 반환한다")
    void propagates_owner_error() {
        // given
        ChangeProductStatusCommand stop = new ChangeProductStatusCommand(1L, 10L, ProductStatus.STOPPED);
        when(changeProductStatusUseCase.execute(stop))
                .thenThrow(new BusinessException(ProductErrorCode.PRODUCT_OWNER_MISMATCH));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new DeleteProductCommand(1L, 10L)));
        assertEquals(ProductErrorCode.PRODUCT_OWNER_MISMATCH, error.getErrorCode());
    }
}
