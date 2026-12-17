package com.ecommerce.project.product.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.project.product.api.request.GetOrderableVariantReq;
import com.ecommerce.project.product.internal.application.command.GetOrderableVariantCommand;
import com.ecommerce.project.product.internal.application.result.GetOrderableVariantResult;
import com.ecommerce.project.product.internal.application.usecase.GetOrderableVariantUseCase;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GetOrderableVariantApiImplTest {
    @Mock private GetOrderableVariantUseCase getOrderableVariantUseCase;
    @InjectMocks private GetOrderableVariantApiImpl api;

    @Test
    @DisplayName("Product 공개 API는 조회 결과를 Entity 없는 스냅샷으로 반환한다")
    void returns_public_snapshot() {
        // given
        when(getOrderableVariantUseCase.execute(new GetOrderableVariantCommand(20L)))
                .thenReturn(new GetOrderableVariantResult(10L, 20L, "노트북 거치대", 10000,
                        List.of(new GetOrderableVariantResult.OptionSelection("Color", "Silver"))));

        // when
        var response = api.execute(new GetOrderableVariantReq(20L));

        // then
        assertEquals(20L, response.variantId());
        assertEquals(10000, response.unitPrice());
        assertEquals("Color", response.options().get(0).optionName());
        assertThrows(UnsupportedOperationException.class, () -> response.options().clear());
        verify(getOrderableVariantUseCase).execute(new GetOrderableVariantCommand(20L));
    }
}
