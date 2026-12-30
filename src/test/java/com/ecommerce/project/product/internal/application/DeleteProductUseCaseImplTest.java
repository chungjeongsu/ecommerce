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
import com.ecommerce.project.product.internal.application.command.DeleteProductCommand;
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
class DeleteProductUseCaseImplTest {
    @Mock private ProductRepository productRepository;
    @Mock private AuthorizeSellerApi authorizeSellerApi;
    @Mock private StartClosingInventoryApi inventoryApi;
    private DeleteProductUseCaseImpl useCase;

    @BeforeEach
    void setUp() {
        useCase = new DeleteProductUseCaseImpl(productRepository, authorizeSellerApi, inventoryApi);
    }

    @Test
    @DisplayName("상품 삭제는 ACTIVE·DELETED Variant 모두의 재고를 배치 마감하고 각 자식 상태를 보존한다")
    void closesAllVariantInventoriesAndPreservesIndividualDeletionStates() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        var option = product.addOption("색상", "빨강", "파랑");
        Variant activeVariant = product.addVariant(10000, List.of(option.getOptionValues().get(0)));
        Variant deletedVariant = product.addVariant(20000, List.of(option.getOptionValues().get(1)));
        ReflectionTestUtils.setField(product, "id", 10L);
        ReflectionTestUtils.setField(activeVariant, "id", 20L);
        ReflectionTestUtils.setField(deletedVariant, "id", 30L);
        product.deleteVariant(deletedVariant);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));
        when(inventoryApi.execute(new StartClosingInventoryReq(List.of(20L, 30L))))
                .thenReturn(new StartClosingInventoryRes(true));

        // when
        var result = useCase.execute(new DeleteProductCommand(1L, 10L));

        // then
        assertEquals(10L, result.productId());
        assertEquals(com.ecommerce.project.product.internal.domain.ProductStatus.DELETED, result.status());
        assertEquals(com.ecommerce.project.product.internal.domain.ProductStatus.DELETED, product.getStatus());
        assertEquals(VariantStatus.ACTIVE, activeVariant.getStatus());
        assertEquals(VariantStatus.DELETED, deletedVariant.getStatus());
        var ordered = org.mockito.Mockito.inOrder(inventoryApi, productRepository);
        ordered.verify(inventoryApi).execute(new StartClosingInventoryReq(List.of(20L, 30L)));
        ordered.verify(productRepository).saveAndFlush(product);
        verify(inventoryApi, org.mockito.Mockito.times(1)).execute(any());
    }

    @Test
    @DisplayName("연결 재고를 먼저 마감하고 대상을 논리 삭제한다")
    void closes_inventory_before_stopping_variant() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Variant variant = product.addVariant(10000, List.of());
        ReflectionTestUtils.setField(variant, "id", 20L);
        ReflectionTestUtils.setField(product, "id", 20L);

        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(20L)).thenReturn(Optional.of(product));
        when(inventoryApi.execute(new StartClosingInventoryReq(20L))).thenReturn(new StartClosingInventoryRes(true));
        when(productRepository.saveAndFlush(product)).thenReturn(product);

        // when
        var result = useCase.execute(new DeleteProductCommand(1L, 20L));

        // then
        assertEquals(com.ecommerce.project.product.internal.domain.ProductStatus.DELETED, result.status());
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
        ReflectionTestUtils.setField(product, "id", 20L);

        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(20L)).thenReturn(Optional.of(product));
        when(inventoryApi.execute(new StartClosingInventoryReq(20L)))
                .thenThrow(new IllegalStateException("Inventory 마감 실패"));

        // when & then
        assertThrows(BusinessException.class,
                () -> useCase.execute(new DeleteProductCommand(1L, 20L)));
        assertEquals(com.ecommerce.project.product.internal.domain.ProductStatus.ACTIVE, product.getStatus());
        verify(productRepository, never()).saveAndFlush(any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {0, 1, 2})
    @DisplayName("판매자·소유권·삭제 상태 검증 실패 시 재고 마감을 호출하지 않는다")
    void validatesBeforeClosing(int scenario) {
        // given
        var product = Product.of(scenario == 1 ? 2L : 1L, "상품이름", null);
        var variant = product.addVariant(100, List.of());
        ReflectionTestUtils.setField(product, "id", 20L);
        ReflectionTestUtils.setField(variant, "id", 20L);
        if (scenario == 2) product.delete();
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L)))
                .thenReturn(new AuthorizeSellerRes(scenario != 0));
        if (scenario != 0) when(productRepository.findForChange(20L)).thenReturn(Optional.of(product));
        // when & then
        assertThrows(BusinessException.class, () -> useCase.execute(new DeleteProductCommand(1L, 20L)));
        verify(inventoryApi, never()).execute(any());
    }
}
