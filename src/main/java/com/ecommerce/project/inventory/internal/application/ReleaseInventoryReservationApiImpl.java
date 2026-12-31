package com.ecommerce.project.inventory.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.ReleaseInventoryReservationApi;
import com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq;
import com.ecommerce.project.inventory.api.response.ReleaseInventoryReservationRes;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryReservation;
import com.ecommerce.project.inventory.internal.domain.InventoryReservationStatus;
import com.ecommerce.project.inventory.internal.exception.InventoryErrorCode;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class ReleaseInventoryReservationApiImpl implements ReleaseInventoryReservationApi {

    private final InventoryRepository inventoryRepository;

    @Override
    @Transactional
    public ReleaseInventoryReservationRes execute(final ReleaseInventoryReservationReq request) {
        ensureValidRequest(request);
        List<Inventory> inventories = findOrderInventoriesForUpdate(request.orderId());
        return releaseReservations(inventories, request.orderId());
    }

    private void ensureValidRequest(final ReleaseInventoryReservationReq request) {
        if (request == null || request.orderId() == null || request.orderId() <= 0) {
            throw new IllegalArgumentException("유효한 주문 ID가 필요합니다.");
        }
    }

    private List<Inventory> findOrderInventoriesForUpdate(final Long orderId) {
        List<Inventory> inventories = inventoryRepository.findAllByOrderIdForUpdateOrderById(orderId);
        if (inventories.isEmpty()) {
            throw new BusinessException(InventoryErrorCode.RESERVATION_NOT_FOUND);
        }
        return inventories;
    }

    private ReleaseInventoryReservationRes releaseReservations(
            final List<Inventory> inventories, final Long orderId
    ) {
        int reservationCount = 0;
        int totalReservedQuantity = 0;
        for (Inventory inventory : inventories) {
            for (InventoryReservation reservation : inventory.getReservations()) {
                if (!reservation.getOrderId().equals(orderId)) {
                    continue;
                }
                if (reservation.getStatus() != InventoryReservationStatus.RESERVED) {
                    throw new BusinessException(InventoryErrorCode.RESERVATION_ALREADY_FINISHED);
                }
                inventory.releaseReservation(reservation);
                reservationCount++;
                totalReservedQuantity += reservation.getQuantity();
            }
        }
        if (reservationCount == 0) {
            throw new BusinessException(InventoryErrorCode.RESERVATION_NOT_FOUND);
        }
        return new ReleaseInventoryReservationRes(reservationCount, totalReservedQuantity);
    }
}
