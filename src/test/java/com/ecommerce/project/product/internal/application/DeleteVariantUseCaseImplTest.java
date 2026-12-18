package com.ecommerce.project.product.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.ChangeVariantStatusCommand;
import com.ecommerce.project.product.internal.application.command.DeleteVariantCommand;
import com.ecommerce.project.product.internal.application.result.ChangeVariantStatusResult;
import com.ecommerce.project.product.internal.application.usecase.ChangeVariantStatusUseCase;
import com.ecommerce.project.product.internal.domain.VariantStatus;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DeleteVariantUseCaseImplTest {
    @Mock private ChangeVariantStatusUseCase changeVariantStatusUseCase;
    @InjectMocks private DeleteVariantUseCaseImpl useCase;

    @Test
    @DisplayName("삭제 요청은 기존 Inventory 연동 중지 흐름을 실행한다")
    void delegates_to_stop_flow() {
        // given
        ChangeVariantStatusCommand stop = new ChangeVariantStatusCommand(1L, 20L, VariantStatus.STOPPED);
        when(changeVariantStatusUseCase.execute(stop))
                .thenReturn(new ChangeVariantStatusResult(20L, VariantStatus.STOPPED));

        // when
        var result = useCase.execute(new DeleteVariantCommand(1L, 20L));

        // then
        assertEquals(20L, result.variantId());
        assertEquals(VariantStatus.STOPPED, result.status());
        verify(changeVariantStatusUseCase).execute(stop);
    }

    @Test
    @DisplayName("Inventory 마감 실패는 삭제 요청에도 전달된다")
    void propagates_inventory_failure() {
        // given
        ChangeVariantStatusCommand stop = new ChangeVariantStatusCommand(1L, 20L, VariantStatus.STOPPED);
        when(changeVariantStatusUseCase.execute(stop))
                .thenThrow(new BusinessException(ProductErrorCode.INVENTORY_CLOSING_FAILED));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new DeleteVariantCommand(1L, 20L)));
        assertEquals(ProductErrorCode.INVENTORY_CLOSING_FAILED, error.getErrorCode());
    }
}
