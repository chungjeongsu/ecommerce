package com.ecommerce.project.inventory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.request.ConfirmInventoryReservationReq;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ConfirmInventoryReservationApiImplTest {
    @Test
    @DisplayName("마지막 예약 확정 시 총량과 가용량을 보존하고 마감을 완료한다")
    void confirmLastReservation() {
        // given
        InventoryRepository repository = mock(InventoryRepository.class);
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();
        inventory.reserve(1L, 2L, 3);
        inventory.startClosing();
        when(repository.findAllByOrderIdForUpdateOrderById(1L)).thenReturn(List.of(inventory));
        ConfirmInventoryReservationApiImpl api = new ConfirmInventoryReservationApiImpl(repository);

        // when
        var result = api.execute(new ConfirmInventoryReservationReq(1L));

        // then
        assertThat(result.confirmedReservationCount()).isEqualTo(1);
        assertThat(result.deductedQuantity()).isEqualTo(3);
        assertThat(inventory.getTotalQuantity()).isEqualTo(10);
        assertThat(inventory.getAllocatedQuantity()).isEqualTo(3);
        assertThat(inventory.getAvailableQuantity()).isEqualTo(7);
        assertThat(inventory.getStatus()).isEqualTo(InventoryStatus.CLOSED);
    }

    @Test
    @DisplayName("이미 확정된 예약은 다시 확정할 수 없다")
    void rejectDuplicate() {
        // given
        InventoryRepository repository = mock(InventoryRepository.class);
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();
        var reservation = inventory.reserve(1L, 2L, 3);
        inventory.confirmReservation(reservation);
        when(repository.findAllByOrderIdForUpdateOrderById(1L)).thenReturn(List.of(inventory));
        ConfirmInventoryReservationApiImpl api = new ConfirmInventoryReservationApiImpl(repository);

        // when & then
        assertThatThrownBy(() -> api.execute(new ConfirmInventoryReservationReq(1L)))
                .isInstanceOf(BusinessException.class);
        assertThat(inventory.getTotalQuantity()).isEqualTo(10);
        assertThat(inventory.getAllocatedQuantity()).isEqualTo(3);
        assertThat(inventory.getAvailableQuantity()).isEqualTo(7);
    }
}
