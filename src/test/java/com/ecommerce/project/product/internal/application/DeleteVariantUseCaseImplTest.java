package com.ecommerce.project.product.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.project.inventory.api.StartClosingInventoryApi;
import com.ecommerce.project.inventory.api.request.StartClosingInventoryReq;
import com.ecommerce.project.inventory.api.response.StartClosingInventoryRes;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.DeleteVariantCommand;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.Variant;
import com.ecommerce.project.product.internal.domain.VariantStatus;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import com.ecommerce.project.user.api.response.AuthorizeSellerRes;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class DeleteVariantUseCaseImplTest {
    @Mock private ProductRepository productRepository;
    @Mock private AuthorizeSellerApi authorizeSellerApi;
    @Mock private StartClosingInventoryApi inventoryApi;
    private DeleteVariantUseCaseImpl useCase;

    @BeforeEach
    void setUp() {
        useCase = new DeleteVariantUseCaseImpl(productRepository, authorizeSellerApi, inventoryApi);
    }

    @Test
    @DisplayName("연결 재고를 먼저 마감하고 대상을 논리 삭제한다")
    void closes_inventory_before_stopping_variant() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Variant variant = product.addVariant(10000, List.of());
        ReflectionTestUtils.setField(variant, "id", 20L);

        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findByVariantIdForChange(20L)).thenReturn(Optional.of(product));
        when(inventoryApi.execute(new StartClosingInventoryReq(20L))).thenReturn(new StartClosingInventoryRes(true));
        when(productRepository.saveAndFlush(product)).thenReturn(product);

        // when
        var result = useCase.execute(new DeleteVariantCommand(1L, 20L));

        // then
        assertEquals(VariantStatus.DELETED, result.status());
        verify(inventoryApi).execute(new StartClosingInventoryReq(20L));
        verify(productRepository).saveAndFlush(product);
    }

    @Test
    @DisplayName("재고 마감 실패 시 삭제 대상은 ACTIVE를 유지한다")
    void leaves_variant_active_when_inventory_close_fails() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Variant variant = product.addVariant(10000, List.of());
        ReflectionTestUtils.setField(variant, "id", 20L);

        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findByVariantIdForChange(20L)).thenReturn(Optional.of(product));
        when(inventoryApi.execute(new StartClosingInventoryReq(20L)))
                .thenThrow(new IllegalStateException("Inventory 마감 실패"));

        // when & then
        assertThrows(BusinessException.class,
                () -> useCase.execute(new DeleteVariantCommand(1L, 20L)));
        assertEquals(VariantStatus.ACTIVE, variant.getStatus());
        verify(productRepository, never()).saveAndFlush(any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {0, 1, 2, 3})
    @DisplayName("판매자·소유권·삭제 상태 검증 실패 시 재고 마감을 호출하지 않는다")
    void validatesBeforeClosing(int scenario) {
        // given
        var product = Product.of(scenario == 1 ? 2L : 1L, "상품이름", null);
        var variant = product.addVariant(100, List.of());
        ReflectionTestUtils.setField(product, "id", 20L);
        ReflectionTestUtils.setField(variant, "id", 20L);
        if (scenario == 2) product.delete();
        if (scenario == 3) product.deleteVariant(variant);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L)))
                .thenReturn(new AuthorizeSellerRes(scenario != 0));
        if (scenario != 0) when(productRepository.findByVariantIdForChange(20L)).thenReturn(Optional.of(product));
        // when & then
        assertThrows(BusinessException.class, () -> useCase.execute(new DeleteVariantCommand(1L, 20L)));
        verify(inventoryApi, never()).execute(any());
    }
}
