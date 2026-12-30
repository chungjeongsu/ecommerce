package com.ecommerce.project.inventory.internal.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@Table(name = "inventory")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Inventory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "inventory_id")
    private Long id;

    @Column(name = "variant_id", nullable = false)
    private Long variantId;

    @Column(name = "total_quantity", nullable = false)
    private int totalQuantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "inventory_status", nullable = false)
    private InventoryStatus status;

    @OneToMany(mappedBy = "inventory", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<InventoryReservation> reservations = new ArrayList<>();

    @Builder(access = AccessLevel.PRIVATE)
    private Inventory(final Long variantId, final int totalQuantity, final InventoryStatus status) {
        this.variantId = validateVariantId(variantId);
        this.totalQuantity = validateTotalQuantity(totalQuantity);
        this.status = java.util.Objects.requireNonNull(status, "재고 상태는 필수입니다.");
    }

    public InventoryReservation reserve(final Long orderId, final Long orderItemId, final int quantity) {
        ensureActive();
        ensureReservationDoesNotExist(orderId);
        ensureReservableQuantity(quantity);

        InventoryReservation reservation = InventoryReservation.of(this, orderId, orderItemId, quantity);
        reservations.add(reservation);
        return reservation;
    }

    public void confirmReservation(final InventoryReservation reservation) {
        ensureReservationProcessingAllowed();
        ensureReservationBelongsToInventory(reservation);
        reservation.confirm();
        if (status == InventoryStatus.CLOSING && reservedQuantity() == 0) {
            close();
        }
    }

    public void releaseReservation(final InventoryReservation reservation) {
        ensureReservationProcessingAllowed();
        ensureReservationBelongsToInventory(reservation);
        reservation.release();
        if (status == InventoryStatus.CLOSING && reservedQuantity() == 0) {
            close();
        }
    }

    public void changeTotalQuantity(final int totalQuantity) {
        if (status == InventoryStatus.CLOSING) {
            throw new IllegalStateException("마감 중인 재고의 수량은 정정할 수 없습니다.");
        }
        int validatedTotalQuantity = validateTotalQuantity(totalQuantity);
        if (validatedTotalQuantity < getAllocatedQuantity()) {
            throw new IllegalArgumentException("총 재고 수량은 배정 수량보다 적을 수 없습니다.");
        }
        this.totalQuantity = validatedTotalQuantity;
    }

    public int getReservedQuantity() {
        return reservedQuantity();
    }

    public int getAllocatedQuantity() {
        return reservations.stream()
                .filter(reservation -> reservation.getStatus() != InventoryReservationStatus.RELEASED)
                .mapToInt(InventoryReservation::getQuantity)
                .sum();
    }

    public int getAvailableQuantity() {
        return totalQuantity - getAllocatedQuantity();
    }

    public boolean hasReservationForOrder(final Long orderId) {
        return reservations.stream().anyMatch(reservation -> reservation.getOrderId().equals(orderId));
    }

    public void close() {
        ensureClosing();
        ensureAllReservationsFinished();
        status = InventoryStatus.CLOSED;
    }

    public void startClosing() {
        ensureActive();
        status = InventoryStatus.CLOSING;
    }

    public void startClosingAndCloseIfFinished() {
        startClosing();
        if (reservedQuantity() == 0) {
            close();
        }
    }

    public void resume() {
        ensureClosed();
        status = InventoryStatus.ACTIVE;
    }

    public static Inventory of(final Long variantId, final int totalQuantity) {
        return of(variantId, totalQuantity, InventoryStatus.ACTIVE);
    }

    public static Inventory of(final Long variantId, final int totalQuantity, final InventoryStatus status) {
        return Inventory.builder()
                .variantId(variantId)
                .totalQuantity(totalQuantity)
                .status(status)
                .build();
    }

    private int reservedQuantity() {
        return reservations.stream()
                .filter(reservation -> reservation.getStatus() == InventoryReservationStatus.RESERVED)
                .mapToInt(InventoryReservation::getQuantity)
                .sum();
    }

    //불변식======================================

    private void ensureReservationProcessingAllowed() {
        if (status == InventoryStatus.CLOSED) {
            throw new IllegalStateException("종료된 재고의 예약은 처리할 수 없습니다.");
        }
    }

    private void ensureActive() {
        if (status != InventoryStatus.ACTIVE) {
            throw new IllegalStateException("활성 상태의 재고만 수행할 수 있습니다.");
        }
    }

    private void ensureClosing() {
        if (status != InventoryStatus.CLOSING) {
            throw new IllegalStateException("마감 중인 재고만 종료할 수 있습니다.");
        }
    }

    private void ensureClosed() {
        if (status != InventoryStatus.CLOSED) {
            throw new IllegalStateException("종료된 재고만 재개할 수 있습니다.");
        }
    }

    private void ensureReservationDoesNotExist(final Long orderId) {
        if (hasReservationForOrder(orderId)) {
            throw new IllegalStateException("동일한 주문의 재고는 중복 예약할 수 없습니다.");
        }
    }

    private void ensureReservableQuantity(final int quantity) {
        int validatedQuantity = validateQuantity(quantity);
        if (validatedQuantity > getAvailableQuantity()) {
            throw new IllegalStateException("예약 수량이 총 재고 수량을 초과할 수 없습니다.");
        }
    }

    private void ensureReservationBelongsToInventory(final InventoryReservation reservation) {
        if (!reservations.contains(reservation)) {
            throw new IllegalArgumentException("해당 재고에 속한 예약만 처리할 수 있습니다.");
        }
    }

    private int validateTotalQuantity(final int totalQuantity) {
        if (totalQuantity < 0) {
            throw new IllegalArgumentException("총 재고 수량은 0 이상이어야 합니다.");
        }
        return totalQuantity;
    }

    private Long validateVariantId(final Long variantId) {
        if (variantId == null) {
            throw new IllegalArgumentException("Variant ID는 필수입니다.");
        }
        return variantId;
    }

    private int validateQuantity(final int quantity) {
        if (quantity < 1) {
            throw new IllegalArgumentException("예약 수량은 1 이상이어야 합니다.");
        }
        return quantity;
    }

    private void ensureAllReservationsFinished() {
        if (reservations.stream().anyMatch(reservation -> reservation.getStatus() == InventoryReservationStatus.RESERVED)) {
            throw new IllegalStateException("예약이 종료되지 않은 재고는 종료할 수 없습니다.");
        }
    }
}
