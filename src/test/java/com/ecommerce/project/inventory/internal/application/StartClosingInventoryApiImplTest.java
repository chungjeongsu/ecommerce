package com.ecommerce.project.inventory.internal.application;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.project.inventory.api.request.StartClosingInventoryReq;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class StartClosingInventoryApiImplTest {
    @Mock private InventoryRepository inventoryRepository;
    @InjectMocks private StartClosingInventoryApiImpl api;

    @Test
    @DisplayName("Inventory가 없으면 없음 결과를 반환한다")
    void returns_absent_when_inventory_missing() {
        // given
        when(inventoryRepository.findAllByVariantIdInForUpdateOrderById(java.util.List.of(10L))).thenReturn(java.util.List.of());

        // when
        var result = api.execute(new StartClosingInventoryReq(10L));

        // then
        assertFalse(result.found());
        verify(inventoryRepository, never()).saveAllAndFlush(any());
    }

    @Test
    @DisplayName("예약이 없는 ACTIVE Inventory를 CLOSED로 저장한다")
    void starts_closing_inventory() {
        // given
        Inventory inventory = Inventory.of(10L, 5);
        inventory.resume();
        when(inventoryRepository.findAllByVariantIdInForUpdateOrderById(java.util.List.of(10L))).thenReturn(java.util.List.of(inventory));

        // when
        var result = api.execute(new StartClosingInventoryReq(10L));

        // then
        assertTrue(result.found());
        assertTrue(inventory.getStatus() == InventoryStatus.CLOSED);
        verify(inventoryRepository).saveAllAndFlush(java.util.List.of(inventory));
    }

    @Test
    @DisplayName("이미 마감 중인 Inventory는 성공으로 처리하고 상태를 유지한다")
    void rejects_inventory_that_cannot_close() {
        // given
        Inventory inventory = Inventory.of(10L, 5);
        inventory.resume();
        inventory.startClosing();
        when(inventoryRepository.findAllByVariantIdInForUpdateOrderById(java.util.List.of(10L))).thenReturn(java.util.List.of(inventory));

        // when
        var result = api.execute(new StartClosingInventoryReq(10L));

        // then
        assertTrue(result.found());
        assertTrue(inventory.getStatus() == InventoryStatus.CLOSING);
        verify(inventoryRepository, never()).saveAllAndFlush(any());
    }
}
