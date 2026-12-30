package com.ecommerce.project.inventory.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.ecommerce.project.inventory.api.request.GetOrderReservationStatusReq;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class GetOrderReservationStatusApiImplTest {
    @Test
    @DisplayName("주문 항목과 Variant 및 수량 전체가 일치하는 RESERVED만 허용한다")
    void requiresExactReservations() {
        // given
        var repository = mock(InventoryRepository.class);
        var inventory = Inventory.of(10L, 20);
        inventory.resume();
        inventory.reserve(1L, 2L, 3);
        when(repository.findAllByOrderIdForUpdateOrderById(1L)).thenReturn(List.of(inventory));
        var api = new GetOrderReservationStatusApiImpl(repository);
        // when
        var exact = api.execute(new GetOrderReservationStatusReq(1L,
                List.of(new GetOrderReservationStatusReq.Item(2L, 10L, 3))));
        // then
        assertThat(exact.reserved()).isTrue();
        assertThat(api.execute(new GetOrderReservationStatusReq(1L,
                List.of(new GetOrderReservationStatusReq.Item(2L, 10L, 4)))).reserved()).isFalse();
        assertThat(api.execute(new GetOrderReservationStatusReq(1L,
                List.of(new GetOrderReservationStatusReq.Item(3L, 10L, 3)))).reserved()).isFalse();
        assertThat(api.execute(new GetOrderReservationStatusReq(1L,
                List.of(new GetOrderReservationStatusReq.Item(2L, 11L, 3)))).reserved()).isFalse();
    }

    @Test
    @DisplayName("누락 추가 확정 해제된 예약은 결제 가능한 예약이 아니다")
    void rejectsMissingExtraAndTerminalReservations() {
        // given
        var repository = mock(InventoryRepository.class);
        var api = new GetOrderReservationStatusApiImpl(repository);
        var request = new GetOrderReservationStatusReq(1L,
                List.of(new GetOrderReservationStatusReq.Item(2L, 10L, 3)));
        var first = Inventory.of(10L, 20);
        first.resume();
        var reservation = first.reserve(1L, 2L, 3);
        var extra = Inventory.of(11L, 20);
        extra.resume();
        extra.reserve(1L, 3L, 1);
        // when & then
        when(repository.findAllByOrderIdForUpdateOrderById(1L)).thenReturn(List.of());
        assertThat(api.execute(request).reserved()).isFalse();
        when(repository.findAllByOrderIdForUpdateOrderById(1L)).thenReturn(List.of(first, extra));
        assertThat(api.execute(request).reserved()).isFalse();
        first.confirmReservation(reservation);
        when(repository.findAllByOrderIdForUpdateOrderById(1L)).thenReturn(List.of(first));
        assertThat(api.execute(request).reserved()).isFalse();
        extra.releaseReservation(extra.getReservations().getFirst());
        when(repository.findAllByOrderIdForUpdateOrderById(1L)).thenReturn(List.of(extra));
        assertThat(api.execute(new GetOrderReservationStatusReq(1L,
                List.of(new GetOrderReservationStatusReq.Item(3L, 11L, 1)))).reserved()).isFalse();
    }
}
