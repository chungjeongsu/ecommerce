package com.ecommerce.project.product.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.api.request.GetInventoryVariantReq;
import com.ecommerce.project.product.internal.domain.Product;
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
class GetInventoryVariantApiImplTest {
    @Mock private ProductRepository productRepository;
    @InjectMocks private GetInventoryVariantApiImpl api;

    @Test
    @DisplayName("재고 조회는 판매자와 상품 및 Variant의 판매 상태를 각각 반환한다")
    void returns_owner_and_independent_statuses() {
        // given
        Product product = Product.of(7L, "조회상품", null);
        var variant = product.addVariant(1000, List.of());
        ReflectionTestUtils.setField(variant, "id", 1L);
        product.activateVariant(variant);
        when(productRepository.findByVariantId(1L)).thenReturn(Optional.of(product));
        // when
        var response = api.execute(new GetInventoryVariantReq(1L));
        // then
        assertEquals(7L, response.sellerId());
        assertFalse(response.productOnSale());
        assertTrue(response.variantActive());
    }

    @Test
    @DisplayName("존재하지 않는 Variant는 조회 오류를 반환한다")
    void rejects_missing_variant() {
        // given
        when(productRepository.findByVariantId(99L)).thenReturn(Optional.empty());
        // when & then
        assertThrows(BusinessException.class, () -> api.execute(new GetInventoryVariantReq(99L)));
    }

    @Test
    @DisplayName("유효하지 않은 Variant ID는 조회 오류를 반환한다")
    void rejects_invalid_variant_id() {
        // when & then
        assertThrows(BusinessException.class, () -> api.execute(new GetInventoryVariantReq(0L)));
    }
}
