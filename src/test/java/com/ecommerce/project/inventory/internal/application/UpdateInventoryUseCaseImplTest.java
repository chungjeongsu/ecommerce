package com.ecommerce.project.inventory.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.internal.application.command.UpdateInventoryCommand;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.inventory.internal.exception.InventoryErrorCode;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.product.api.GetInventoryVariantApi;
import com.ecommerce.project.product.api.request.GetInventoryVariantReq;
import com.ecommerce.project.product.api.response.GetInventoryVariantRes;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import com.ecommerce.project.user.api.response.AuthorizeSellerRes;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UpdateInventoryUseCaseImplTest {
    @Mock InventoryRepository inventoryRepository;
    @Mock AuthorizeSellerApi authorizeSellerApi;
    @Mock GetInventoryVariantApi getInventoryVariantApi;
    @InjectMocks UpdateInventoryUseCaseImpl useCase;

    @Test
    @DisplayName("판매자가 소유한 활성 재고의 총 수량을 변경한다")
    void updates_inventory_quantity() {
        // given
        Inventory inventory = Inventory.of(2L, 10);
        var reservation = inventory.reserve(10L, 20L, 3);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(getInventoryVariantApi.execute(new GetInventoryVariantReq(2L)))
                .thenReturn(new GetInventoryVariantRes(1L, true, true));
        when(inventoryRepository.findByVariantIdForUpdate(2L)).thenReturn(Optional.of(inventory));
        when(inventoryRepository.saveAndFlush(inventory)).thenReturn(inventory);

        // when
        var result = useCase.execute(new UpdateInventoryCommand(1L, 2L, 8));

        // then
        assertEquals(8, result.totalQuantity());
        assertEquals(InventoryStatus.ACTIVE, result.status());
        assertEquals(3, inventory.getReservedQuantity());
        assertEquals(com.ecommerce.project.inventory.internal.domain.InventoryReservationStatus.RESERVED,
                reservation.getStatus());
        verify(inventoryRepository).findByVariantIdForUpdate(2L);
    }

    @Test
    @DisplayName("권한이 없는 사용자는 재고 수량을 변경할 수 없다")
    void rejects_unauthorized_seller() {
        // given
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(false));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new UpdateInventoryCommand(1L, 2L, 10)));
        assertEquals(InventoryErrorCode.SELLER_NOT_AUTHORIZED, error.getErrorCode());
        verify(getInventoryVariantApi, never()).execute(any());
    }

    @Test
    @DisplayName("다른 판매자의 Variant 재고는 변경할 수 없다")
    void rejects_variant_owned_by_another_seller() {
        // given
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(getInventoryVariantApi.execute(new GetInventoryVariantReq(2L)))
                .thenReturn(new GetInventoryVariantRes(3L, true, true));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new UpdateInventoryCommand(1L, 2L, 10)));
        assertEquals(InventoryErrorCode.VARIANT_OWNER_MISMATCH, error.getErrorCode());
        verify(inventoryRepository, never()).findByVariantIdForUpdate(any());
    }

    @Test
    @DisplayName("재고가 없는 Variant의 수량 변경은 찾을 수 없음 오류를 반환한다")
    void rejects_missing_inventory() {
        // given
        authorizeSellerAndVariant();
        when(inventoryRepository.findByVariantIdForUpdate(2L)).thenReturn(Optional.empty());

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new UpdateInventoryCommand(1L, 2L, 10)));
        assertEquals(InventoryErrorCode.INVENTORY_NOT_FOUND, error.getErrorCode());
    }

    @Test
    @DisplayName("CLOSING 또는 CLOSED 재고의 수량은 변경할 수 없다")
    void rejects_non_active_inventory() {
        // given
        authorizeSellerAndVariant();
        Inventory inventory = Inventory.of(2L, 10, InventoryStatus.CLOSED);
        when(inventoryRepository.findByVariantIdForUpdate(2L)).thenReturn(Optional.of(inventory));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new UpdateInventoryCommand(1L, 2L, 10)));
        assertEquals(InventoryErrorCode.INVENTORY_NOT_ACTIVE, error.getErrorCode());
        assertEquals(10, inventory.getTotalQuantity());
        verify(inventoryRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("예약 수량보다 적은 총 수량은 변경하지 않는다")
    void rejects_total_quantity_below_reserved_quantity() {
        // given
        authorizeSellerAndVariant();
        Inventory inventory = Inventory.of(2L, 10);
        inventory.reserve(10L, 20L, 3);
        when(inventoryRepository.findByVariantIdForUpdate(2L)).thenReturn(Optional.of(inventory));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new UpdateInventoryCommand(1L, 2L, 2)));
        assertEquals(InventoryErrorCode.RESERVED_QUANTITY_EXCEEDED, error.getErrorCode());
        assertEquals(10, inventory.getTotalQuantity());
        verify(inventoryRepository, never()).saveAndFlush(any());
    }

    private void authorizeSellerAndVariant() {
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(getInventoryVariantApi.execute(new GetInventoryVariantReq(2L)))
                .thenReturn(new GetInventoryVariantRes(1L, true, true));
    }
}
