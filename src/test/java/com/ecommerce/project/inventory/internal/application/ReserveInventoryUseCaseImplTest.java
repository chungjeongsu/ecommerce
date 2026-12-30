package com.ecommerce.project.inventory.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.internal.application.command.ReserveInventoryCommand;
import com.ecommerce.project.inventory.internal.application.result.ReserveInventoryResult;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.inventory.internal.exception.InventoryErrorCode;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.product.api.LockProductVariantsApi;
import com.ecommerce.project.product.api.request.LockProductVariantsReq;
import com.ecommerce.project.product.api.response.LockProductVariantsRes;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReserveInventoryUseCaseImplTest {
    @Mock InventoryRepository inventoryRepository;
    @Mock LockProductVariantsApi getOrderableVariantApi;
    @InjectMocks ReserveInventoryUseCaseImpl useCase;

    @org.junit.jupiter.api.BeforeEach
    void productsExist() {
        org.mockito.Mockito.lenient().when(getOrderableVariantApi.execute(any())).thenAnswer(call -> {
            LockProductVariantsReq req = call.getArgument(0);
            return new LockProductVariantsRes(req.variantIds().stream().map(id ->
                    new LockProductVariantsRes.VariantInfo(id, 1L, 1L, false, false, 100, "Item", List.of())).toList());
        });
    }

    @Test
    @DisplayName("모든 주문 항목의 재고를 잠근 뒤 한 번에 예약한다")
    void reserves_all_order_items() {
        // given
        Inventory firstInventory = Inventory.of(10L, 5);
        firstInventory.resume();
        Inventory secondInventory = Inventory.of(20L, 8);
        secondInventory.resume();
        List<ReserveInventoryCommand.OrderItem> items = List.of(
                new ReserveInventoryCommand.OrderItem(101L, 10L, 3),
                new ReserveInventoryCommand.OrderItem(102L, 20L, 4));
        when(inventoryRepository.findAllByVariantIdInForUpdateOrderById(List.of(10L, 20L)))
                .thenReturn(List.of(firstInventory, secondInventory));

        // when
        var result = useCase.execute(new ReserveInventoryCommand(100L, items));

        // then
        assertTrue(result.reserved());
        assertTrue(result.shortages().isEmpty());
        assertEquals(3, firstInventory.getReservedQuantity());
        assertEquals(4, secondInventory.getReservedQuantity());
        verify(getOrderableVariantApi).execute(new LockProductVariantsReq(List.of(10L, 20L)));
        verify(inventoryRepository).saveAllAndFlush(List.of(firstInventory, secondInventory));
    }

    @Test
    @DisplayName("부족한 모든 항목을 반환하고 어떤 예약도 생성하지 않는다")
    void returns_every_shortage_without_reserving_any_item() {
        // given
        Inventory firstInventory = Inventory.of(10L, 2);
        firstInventory.resume();
        Inventory secondInventory = Inventory.of(20L, 3);
        secondInventory.resume();
        List<ReserveInventoryCommand.OrderItem> items = List.of(
                new ReserveInventoryCommand.OrderItem(101L, 10L, 3),
                new ReserveInventoryCommand.OrderItem(102L, 20L, 4));
        when(inventoryRepository.findAllByVariantIdInForUpdateOrderById(List.of(10L, 20L)))
                .thenReturn(List.of(firstInventory, secondInventory));

        // when
        var result = useCase.execute(new ReserveInventoryCommand(100L, items));

        // then
        assertFalse(result.reserved());
        assertEquals(List.of(
                new ReserveInventoryResult.Shortage(10L, 3, 2),
                new ReserveInventoryResult.Shortage(20L, 4, 3)), result.shortages());
        assertEquals(0, firstInventory.getReservedQuantity());
        assertEquals(0, secondInventory.getReservedQuantity());
        verify(inventoryRepository, never()).saveAllAndFlush(any());
    }

    @Test
    @DisplayName("같은 주문에 이미 예약된 Inventory는 다른 주문 항목 ID로 다시 예약할 수 없다")
    void rejects_duplicate_reservation_for_same_order_and_inventory() {
        // given
        Inventory inventory = Inventory.of(10L, 10);
        inventory.resume();
        inventory.reserve(100L, 101L, 1);
        when(inventoryRepository.findAllByVariantIdInForUpdateOrderById(List.of(10L)))
                .thenReturn(List.of(inventory));

        // when & then
        BusinessException error = assertThrows(BusinessException.class, () -> useCase.execute(
                new ReserveInventoryCommand(100L,
                        List.of(new ReserveInventoryCommand.OrderItem(102L, 10L, 1)))));
        assertEquals(InventoryErrorCode.DUPLICATE_INVENTORY_RESERVATION, error.getErrorCode());
        assertEquals(1, inventory.getReservations().size());
        verify(inventoryRepository, never()).saveAllAndFlush(any());
    }

    @Test
    @DisplayName("같은 Variant가 여러 주문 항목에 있으면 예약을 시작하지 않는다")
    void rejects_duplicate_variant_lines_before_locking_inventories() {
        // given
        ReserveInventoryCommand command = new ReserveInventoryCommand(100L, List.of(
                new ReserveInventoryCommand.OrderItem(101L, 10L, 1),
                new ReserveInventoryCommand.OrderItem(102L, 10L, 2)));

        // when & then
        BusinessException error = assertThrows(BusinessException.class, () -> useCase.execute(command));
        assertEquals(InventoryErrorCode.DUPLICATE_INVENTORY_RESERVATION, error.getErrorCode());
        verify(inventoryRepository, never()).findAllByVariantIdInForUpdateOrderById(any());
    }

    @Test
    @DisplayName("상품 검증 실패 시 Inventory 잠금 전에 예약을 거절한다")
    void rejects_unorderable_variant_before_locking_inventory() {
        // given
        when(getOrderableVariantApi.execute(new LockProductVariantsReq(List.of(10L))))
                .thenThrow(new BusinessException(InventoryErrorCode.INVENTORY_NOT_ACTIVE));

        // when & then
        assertThrows(BusinessException.class, () -> useCase.execute(new ReserveInventoryCommand(100L,
                List.of(new ReserveInventoryCommand.OrderItem(101L, 10L, 1)))));
        verify(inventoryRepository, never()).findAllByVariantIdInForUpdateOrderById(any());
    }

    @Test
    @DisplayName("ACTIVE가 아닌 Inventory는 주문 예약에 사용할 수 없다")
    void rejects_non_active_inventory() {
        // given
        Inventory inventory = Inventory.of(10L, 10, InventoryStatus.CLOSED);
        when(inventoryRepository.findAllByVariantIdInForUpdateOrderById(List.of(10L)))
                .thenReturn(List.of(inventory));

        // when & then
        BusinessException error = assertThrows(BusinessException.class, () -> useCase.execute(
                new ReserveInventoryCommand(100L,
                        List.of(new ReserveInventoryCommand.OrderItem(101L, 10L, 1)))));
        assertEquals(InventoryErrorCode.INVENTORY_NOT_ACTIVE, error.getErrorCode());
        assertEquals(0, inventory.getReservations().size());
        verify(inventoryRepository, never()).saveAllAndFlush(any());
    }

    @Test
    @DisplayName("예약 대상 Inventory가 없으면 찾을 수 없음 오류를 반환한다")
    void rejects_missing_inventory() {
        // given
        when(inventoryRepository.findAllByVariantIdInForUpdateOrderById(List.of(10L))).thenReturn(List.of());

        // when & then
        BusinessException error = assertThrows(BusinessException.class, () -> useCase.execute(
                new ReserveInventoryCommand(100L,
                        List.of(new ReserveInventoryCommand.OrderItem(101L, 10L, 1)))));
        assertEquals(InventoryErrorCode.INVENTORY_NOT_FOUND, error.getErrorCode());
    }
}
