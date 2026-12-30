package com.ecommerce.project.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.ecommerce.project.inventory.api.request.GetOrderReservationStatusReq;
import com.ecommerce.project.inventory.internal.application.GetOrderReservationStatusApiImpl;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.support.MySqlDataJpaTest;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

@MySqlDataJpaTest
@Import(GetOrderReservationStatusApiImpl.class)
class GetOrderReservationStatusApiIntegrationTest {
    @Autowired InventoryRepository repository;
    @Autowired GetOrderReservationStatusApiImpl api;

    @Test
    @DisplayName("실제 저장된 전체 예약과 주문 기대 항목을 대조한다")
    void checksPersistedReservations() {
        // given
        var inventory = Inventory.of(987654L, 10);
        inventory.resume();
        inventory.reserve(987L, 9871L, 2);
        repository.saveAndFlush(inventory);
        var request = new GetOrderReservationStatusReq(987L,
                List.of(new GetOrderReservationStatusReq.Item(9871L, 987654L, 2)));
        // when
        var result = api.execute(request);
        // then
        assertThat(result.reserved()).isTrue();
        assertThat(api.execute(new GetOrderReservationStatusReq(987L,
                List.of(new GetOrderReservationStatusReq.Item(9871L, 987654L, 3)))).reserved()).isFalse();
    }
    @Test
    @DisplayName("저장된 예약이 누락 추가 확정 또는 해제 상태이면 거절한다")
    void rejectsPersistedMismatchAndTerminalStates() {
        // given
        var inventory = Inventory.of(987655L, 10);
        inventory.resume();
        inventory.reserve(988L, 9881L, 2);
        repository.saveAndFlush(inventory);
        var item = new GetOrderReservationStatusReq.Item(9881L, 987655L, 2);
        var request = new GetOrderReservationStatusReq(988L, List.of(item));
        // when & then
        assertThat(api.execute(new GetOrderReservationStatusReq(989L, List.of(item))).reserved()).isFalse();
        assertThat(api.execute(new GetOrderReservationStatusReq(988L, List.of(item,
                new GetOrderReservationStatusReq.Item(9882L, 987656L, 1)))).reserved()).isFalse();
        var extra = Inventory.of(987656L, 10);
        extra.resume();
        extra.reserve(988L, 9882L, 1);
        repository.saveAndFlush(extra);
        assertThat(api.execute(request).reserved()).isFalse();
        var roots = repository.findAllByOrderIdForUpdateOrderById(988L);
        for (var root : roots) {
            root.confirmReservation(root.getReservations().getFirst());
        }
        repository.flush();
        assertThat(api.execute(request).reserved()).isFalse();
        var released = Inventory.of(987657L, 10);
        released.resume();
        var reservation = released.reserve(990L, 9901L, 1);
        released.releaseReservation(reservation);
        repository.saveAndFlush(released);
        assertThat(api.execute(new GetOrderReservationStatusReq(990L,
                List.of(new GetOrderReservationStatusReq.Item(9901L, 987657L, 1)))).reserved()).isFalse();
    }

}
