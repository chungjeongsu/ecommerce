package com.ecommerce.project.inventory.internal.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class InventoryTest {

    @Test
    @DisplayName("재고는 수량을 보존한 종료 상태로 생성한다")
    void inventory_starts_closed() {
        // given
        Inventory inventory = Inventory.of(1L, 10);

        // when
        InventoryStatus status = inventory.getStatus();

        // then
        assertEquals(InventoryStatus.CLOSED, status);
        assertEquals(1L, inventory.getVariantId());
        assertEquals(10, inventory.getTotalQuantity());
        assertThrows(IllegalStateException.class, () -> inventory.reserve(1L, 1L, 1));
    }

    @Test
    @DisplayName("중지된 Variant의 재고는 종료 상태로 생성할 수 있다")
    void stopped_variant_inventory_starts_closed() {
        // given
        Inventory inventory = Inventory.of(1L, 0, InventoryStatus.CLOSED);

        // when
        InventoryStatus status = inventory.getStatus();

        // then
        assertEquals(InventoryStatus.CLOSED, status);
        assertEquals(0, inventory.getTotalQuantity());
    }

    @Test
    @DisplayName("총 재고 수량은 0 이상이어야 한다")
    void total_quantity_must_not_be_negative() {
        // given
        int invalidQuantity = -1;

        // when & then
        assertThrows(IllegalArgumentException.class, () -> Inventory.of(1L, invalidQuantity));
    }

    @Test
    @DisplayName("재고에는 Variant ID가 필요하다")
    void variant_id_is_required() {
        // when & then
        assertThrows(IllegalArgumentException.class, () -> Inventory.of(null, 10));
    }

    @Test
    @DisplayName("활성 재고는 예약을 생성할 수 있어야 한다")
    void active_inventory_can_reserve() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();

        // when
        InventoryReservation reservation = inventory.reserve(10L, 20L, 3);

        // then
        assertEquals(InventoryReservationStatus.RESERVED, reservation.getStatus());
        assertEquals(1, inventory.getReservations().size());
    }

    @Test
    @DisplayName("예약 수량이 총 재고를 초과하면 예약할 수 없어야 한다")
    void reservation_quantity_cannot_exceed_total_quantity() {
        // given
        Inventory inventory = Inventory.of(1L, 5);
        inventory.resume();

        // when & then
        assertThrows(IllegalStateException.class, () -> inventory.reserve(10L, 20L, 6));
    }

    @Test
    @DisplayName("예약 수량의 합계가 총 재고를 초과하면 예약할 수 없어야 한다")
    void cumulative_reservation_quantity_cannot_exceed_total_quantity() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();
        inventory.reserve(10L, 20L, 6);

        // when & then
        assertThrows(IllegalStateException.class, () -> inventory.reserve(11L, 21L, 5));
    }

    @Test
    @DisplayName("같은 주문의 같은 재고는 주문상품 ID가 달라도 중복 예약할 수 없어야 한다")
    void same_order_cannot_reserve_same_inventory_twice_for_different_order_items() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();
        inventory.reserve(10L, 20L, 1);

        // when & then
        assertThrows(IllegalStateException.class, () -> inventory.reserve(10L, 21L, 1));
        assertEquals(1, inventory.getReservations().size());
        assertEquals(1, inventory.getReservedQuantity());
    }

    @Test
    @DisplayName("예약 수량이 1 미만이면 상태를 변경하지 않는다")
    void reservation_quantity_must_be_positive_without_changing_inventory() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();

        // when & then
        assertThrows(IllegalArgumentException.class, () -> inventory.reserve(10L, 20L, 0));
        assertEquals(0, inventory.getReservations().size());
        assertEquals(0, inventory.getReservedQuantity());
        assertEquals(10, inventory.getTotalQuantity());
    }

    @Test
    @DisplayName("예약 수량이 가용 재고를 넘으면 상태를 변경하지 않는다")
    void reservation_quantity_cannot_exceed_available_quantity_without_changing_inventory() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();
        inventory.reserve(10L, 20L, 6);

        // when & then
        assertThrows(IllegalStateException.class, () -> inventory.reserve(11L, 21L, 5));
        assertEquals(1, inventory.getReservations().size());
        assertEquals(6, inventory.getReservedQuantity());
        assertEquals(4, inventory.getAvailableQuantity());
        assertEquals(10, inventory.getTotalQuantity());
    }

    @Test
    @DisplayName("ACTIVE가 아닌 Inventory는 예약할 수 없고 기존 상태를 보존한다")
    void non_active_inventory_cannot_reserve_without_changing_inventory() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();
        inventory.startClosing();

        // when & then
        assertThrows(IllegalStateException.class, () -> inventory.reserve(10L, 20L, 1));
        assertEquals(InventoryStatus.CLOSING, inventory.getStatus());
        assertEquals(0, inventory.getReservations().size());
        assertEquals(10, inventory.getTotalQuantity());
    }

    @Test
    @DisplayName("예약 확정 시 총량과 배정량 및 가용량을 보존한다")
    void confirming_reservation_preserves_quantities() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();
        InventoryReservation reservation = inventory.reserve(10L, 20L, 3);

        // when
        inventory.confirmReservation(reservation);

        // then
        assertEquals(10, inventory.getTotalQuantity());
        assertEquals(3, inventory.getAllocatedQuantity());
        assertEquals(7, inventory.getAvailableQuantity());
        assertEquals(InventoryReservationStatus.CONFIRMED, reservation.getStatus());
    }

    @Test
    @DisplayName("예약 해제 시 예약 상태가 해제되고 총 재고는 유지되어야 한다")
    void releasing_reservation_keeps_total_quantity() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();
        InventoryReservation reservation = inventory.reserve(10L, 20L, 3);

        // when
        inventory.releaseReservation(reservation);

        // then
        assertEquals(InventoryReservationStatus.RELEASED, reservation.getStatus());
        assertEquals(10, inventory.getTotalQuantity());
    }

    @Test
    @DisplayName("활성 재고의 총 수량을 늘리거나 예약량 이상으로 줄인다")
    void changes_total_quantity_without_changing_reservations() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();
        InventoryReservation reservation = inventory.reserve(10L, 20L, 3);

        // when
        inventory.changeTotalQuantity(15);
        inventory.changeTotalQuantity(8);

        // then
        assertEquals(8, inventory.getTotalQuantity());
        assertEquals(3, inventory.getReservedQuantity());
        assertEquals(InventoryReservationStatus.RESERVED, reservation.getStatus());
    }

    @Test
    @DisplayName("예약 수량보다 적은 총 수량으로 변경하지 않고 기존 재고를 보존한다")
    void does_not_change_total_quantity_below_reserved_quantity() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();
        inventory.reserve(10L, 20L, 3);

        // when & then
        assertThrows(IllegalArgumentException.class, () -> inventory.changeTotalQuantity(2));
        assertEquals(10, inventory.getTotalQuantity());
        assertEquals(3, inventory.getReservedQuantity());
    }

    @Test
    @DisplayName("총 수량 변경은 0 이상이어야 한다")
    void changed_total_quantity_must_not_be_negative() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();

        // when & then
        assertThrows(IllegalArgumentException.class, () -> inventory.changeTotalQuantity(-1));
        assertEquals(10, inventory.getTotalQuantity());
    }

    @Test
    @DisplayName("마감 중인 재고의 총 수량을 변경하지 않는다")
    void cannot_change_total_quantity_when_inventory_is_not_active() {
        // given
        Inventory closingInventory = Inventory.of(1L, 10);
        closingInventory.resume();
        closingInventory.startClosing();
        Inventory closedInventory = Inventory.of(2L, 10, InventoryStatus.CLOSED);

        // when & then
        assertThrows(IllegalStateException.class, () -> closingInventory.changeTotalQuantity(15));
        closedInventory.changeTotalQuantity(15);
        assertEquals(10, closingInventory.getTotalQuantity());
        assertEquals(15, closedInventory.getTotalQuantity());
        assertEquals(InventoryStatus.CLOSED, closedInventory.getStatus());
    }

    @Test
    @DisplayName("활성 재고는 마감 중 상태로 전환할 수 있어야 한다")
    void active_inventory_can_start_closing() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();

        // when
        inventory.startClosing();

        // then
        assertEquals(InventoryStatus.CLOSING, inventory.getStatus());
    }

    @Test
    @DisplayName("마감 중인 재고는 신규 예약을 생성할 수 없어야 한다")
    void closing_inventory_cannot_reserve() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();
        inventory.startClosing();

        // when & then
        assertThrows(IllegalStateException.class, () -> inventory.reserve(10L, 20L, 1));
    }

    @Test
    @DisplayName("예약이 남아 있는 재고는 종료할 수 없어야 한다")
    void inventory_with_reserved_reservation_cannot_close() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();
        inventory.reserve(10L, 20L, 3);
        inventory.startClosing();

        // when & then
        assertThrows(IllegalStateException.class, inventory::close);
    }

    @Test
    @DisplayName("마감 중인 재고의 기존 예약은 해제할 수 있어야 한다")
    void closing_inventory_can_release_existing_reservation() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();
        InventoryReservation reservation = inventory.reserve(10L, 20L, 3);
        inventory.startClosing();

        // when
        inventory.releaseReservation(reservation);

        // then
        assertEquals(InventoryReservationStatus.RELEASED, reservation.getStatus());
    }

    @Test
    @DisplayName("다른 재고에 속한 예약은 처리할 수 없어야 한다")
    void reservation_from_another_inventory_cannot_be_processed() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();
        Inventory anotherInventory = Inventory.of(2L, 10);
        anotherInventory.resume();
        InventoryReservation reservation = anotherInventory.reserve(10L, 20L, 3);

        // when & then
        assertThrows(IllegalArgumentException.class, () -> inventory.confirmReservation(reservation));
        assertEquals(InventoryReservationStatus.RESERVED, reservation.getStatus());
    }

    @Test
    @DisplayName("마지막 예약 해제 시 재고가 자동 종료되어야 한다")
    void closing_inventory_can_close_after_reservations_finish() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();
        InventoryReservation reservation = inventory.reserve(10L, 20L, 3);
        inventory.startClosing();

        // when
        inventory.releaseReservation(reservation);

        // then
        assertEquals(InventoryStatus.CLOSED, inventory.getStatus());
    }

    @Test
    @DisplayName("종료된 재고는 활성 상태로 재개할 수 있어야 한다")
    void closed_inventory_can_resume() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();
        inventory.startClosing();
        inventory.close();

        // when
        inventory.resume();

        // then
        assertEquals(InventoryStatus.ACTIVE, inventory.getStatus());
    }

    @Test
    @DisplayName("확정과 예약은 배정량에 포함하고 해제 이력은 제외한다")
    void allocated_quantity_includes_confirmed_and_reserved_only() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();
        var confirmed = inventory.reserve(1L, 1L, 3);
        var released = inventory.reserve(2L, 2L, 2);
        inventory.reserve(3L, 3L, 1);
        // when
        inventory.confirmReservation(confirmed);
        inventory.releaseReservation(released);
        // then
        assertEquals(1, inventory.getReservedQuantity());
        assertEquals(4, inventory.getAllocatedQuantity());
        assertEquals(6, inventory.getAvailableQuantity());
        assertEquals(3, inventory.getReservations().size());
        assertEquals(InventoryReservationStatus.RELEASED, released.getStatus());
        assertThrows(IllegalArgumentException.class, () -> inventory.changeTotalQuantity(3));
        assertEquals(10, inventory.getTotalQuantity());
        inventory.changeTotalQuantity(4);
        assertEquals(0, inventory.getAvailableQuantity());
        assertEquals(InventoryStatus.ACTIVE, inventory.getStatus());
    }

    @Test
    @DisplayName("마지막 예약 확정으로 종료한 뒤 배정량 이상 정정하고 이력을 유지하며 재개한다")
    void closes_corrects_and_resumes_with_confirmed_history() {
        // given
        Inventory inventory = Inventory.of(1L, 10);
        inventory.resume();
        var reservation = inventory.reserve(1L, 1L, 3);
        inventory.startClosing();
        // when
        inventory.confirmReservation(reservation);
        // then
        assertEquals(InventoryStatus.CLOSED, inventory.getStatus());
        assertEquals(10, inventory.getTotalQuantity());
        assertEquals(7, inventory.getAvailableQuantity());
        assertThrows(IllegalStateException.class, () -> inventory.confirmReservation(reservation));
        assertThrows(IllegalStateException.class, () -> inventory.releaseReservation(reservation));
        assertThrows(IllegalArgumentException.class, () -> inventory.changeTotalQuantity(2));
        inventory.changeTotalQuantity(3);
        assertEquals(InventoryStatus.CLOSED, inventory.getStatus());
        inventory.resume();
        assertEquals(0, inventory.getAvailableQuantity());
        assertEquals(InventoryReservationStatus.CONFIRMED, reservation.getStatus());
        assertThrows(IllegalStateException.class, () -> inventory.reserve(2L, 2L, 1));
    }

}
