package com.ecommerce.project.product.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.project.product.internal.application.command.ChangeProductStatusCommand;
import com.ecommerce.project.product.internal.application.command.ResumeProductCommand;
import com.ecommerce.project.product.internal.application.result.ChangeProductStatusResult;
import com.ecommerce.project.product.internal.application.usecase.ChangeProductStatusUseCase;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ResumeProductUseCaseImplTest {
    @Mock private ChangeProductStatusUseCase changeProductStatusUseCase;
    @InjectMocks private ResumeProductUseCaseImpl useCase;

    @Test
    @DisplayName("상품 재개는 ON_SALE 상태 변경 흐름을 사용한다")
    void delegates_to_status_change() {
        // given
        ChangeProductStatusCommand command = new ChangeProductStatusCommand(1L, 10L, ProductStatus.ON_SALE);
        when(changeProductStatusUseCase.execute(command))
                .thenReturn(new ChangeProductStatusResult(10L, ProductStatus.ON_SALE));

        // when
        var result = useCase.execute(new ResumeProductCommand(1L, 10L));

        // then
        assertEquals(ProductStatus.ON_SALE, result.status());
        verify(changeProductStatusUseCase).execute(command);
    }
}
