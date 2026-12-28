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
import com.ecommerce.project.product.internal.application.command.ChangeVariantStatusCommand;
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
class ChangeVariantStatusUseCaseFacadeTest {
    @Mock private ProductRepository productRepository;
    @Mock private AuthorizeSellerApi authorizeSellerApi;
    @Mock private StartClosingInventoryApi inventoryApi;
    private ChangeVariantStatusUseCaseFacade facade;

    @BeforeEach
    void setUp() {
        facade = new ChangeVariantStatusUseCaseFacade(productRepository, authorizeSellerApi, inventoryApi);
    }

    @Test
    @DisplayName("Inventory를 먼저 마감하고 Variant를 중지한다")
    void closes_inventory_before_stopping_variant() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Variant variant = product.addVariant(10000, List.of());
        ReflectionTestUtils.setField(variant, "id", 20L);
        product.activateVariant(variant);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findByVariantIdForChange(20L)).thenReturn(Optional.of(product));
        when(inventoryApi.execute(new StartClosingInventoryReq(20L))).thenReturn(new StartClosingInventoryRes(true));
        when(productRepository.saveAndFlush(product)).thenReturn(product);

        // when
        var result = facade.execute(new ChangeVariantStatusCommand(1L, 20L, VariantStatus.STOPPED));

        // then
        assertEquals(VariantStatus.STOPPED, result.status());
        verify(inventoryApi).execute(new StartClosingInventoryReq(20L));
        verify(productRepository).saveAndFlush(product);
    }

    @Test
    @DisplayName("Inventory 마감 실패 시 Variant는 ACTIVE를 유지한다")
    void leaves_variant_active_when_inventory_close_fails() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Variant variant = product.addVariant(10000, List.of());
        ReflectionTestUtils.setField(variant, "id", 20L);
        product.activateVariant(variant);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findByVariantIdForChange(20L)).thenReturn(Optional.of(product));
        when(inventoryApi.execute(new StartClosingInventoryReq(20L)))
                .thenThrow(new IllegalStateException("Inventory 마감 실패"));

        // when & then
        assertThrows(BusinessException.class,
                () -> facade.execute(new ChangeVariantStatusCommand(1L, 20L, VariantStatus.STOPPED)));
        assertEquals(VariantStatus.ACTIVE, variant.getStatus());
        verify(productRepository, never()).saveAndFlush(any());
    }
}
