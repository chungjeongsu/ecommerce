package com.ecommerce.project.product.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.GetOrderableVariantCommand;
import com.ecommerce.project.product.internal.domain.Option;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.domain.Variant;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class GetOrderableVariantUseCaseImplTest {
    @Mock private ProductRepository productRepository;
    @InjectMocks private GetOrderableVariantUseCaseImpl useCase;

    @Test
    @DisplayName("판매 중인 상품의 ACTIVE Variant 정보를 불변 결과로 반환한다")
    void returns_orderable_snapshot() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option color = product.addOption("Color", "Silver");
        Variant variant = product.addVariant(10000, List.of(color.getOptionValues().get(0)));
        product.activateVariant(variant);
        product.changeStatus(ProductStatus.ON_SALE);
        ReflectionTestUtils.setField(product, "id", 10L);
        ReflectionTestUtils.setField(variant, "id", 20L);
        when(productRepository.findByVariantIdForChange(20L)).thenReturn(Optional.of(product));

        // when
        var result = useCase.execute(new GetOrderableVariantCommand(20L));

        // then
        assertEquals(10L, result.productId());
        assertEquals(20L, result.variantId());
        assertEquals("노트북 거치대", result.productName());
        assertEquals(10000, result.unitPrice());
        assertEquals("Color", result.options().get(0).optionName());
        assertEquals("Silver", result.options().get(0).valueName());
        assertThrows(UnsupportedOperationException.class, () -> result.options().clear());
    }

    @Test
    @DisplayName("판매 중지 상품의 Variant는 주문 가능 결과를 주지 않는다")
    void rejects_stopped_product() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Variant variant = product.addVariant(10000, List.of());
        product.activateVariant(variant);
        ReflectionTestUtils.setField(variant, "id", 20L);
        when(productRepository.findByVariantIdForChange(20L)).thenReturn(Optional.of(product));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new GetOrderableVariantCommand(20L)));
        assertEquals(ProductErrorCode.VARIANT_NOT_ORDERABLE, error.getErrorCode());
    }

    @Test
    @DisplayName("없는 Variant는 주문 가능 결과를 주지 않는다")
    void rejects_missing_variant() {
        // given
        when(productRepository.findByVariantIdForChange(20L)).thenReturn(Optional.empty());

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new GetOrderableVariantCommand(20L)));
        assertEquals(ProductErrorCode.VARIANT_NOT_FOUND, error.getErrorCode());
    }
}
