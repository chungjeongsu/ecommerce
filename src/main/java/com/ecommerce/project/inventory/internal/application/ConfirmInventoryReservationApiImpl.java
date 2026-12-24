package com.ecommerce.project.inventory.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.ConfirmInventoryReservationApi;
import com.ecommerce.project.inventory.api.request.ConfirmInventoryReservationReq;
import com.ecommerce.project.inventory.api.response.ConfirmInventoryReservationRes;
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
public class ConfirmInventoryReservationApiImpl implements ConfirmInventoryReservationApi {
    private final InventoryRepository inventoryRepository;

    @Override
    @Transactional
    public ConfirmInventoryReservationRes execute(ConfirmInventoryReservationReq request) {
        if (request == null || request.orderId() == null || request.orderId() <= 0) {
            throw new IllegalArgumentException("유효한 주문 ID가 필요합니다.");
        }
        List<Inventory> inventories = inventoryRepository.findAllByOrderIdForUpdateOrderById(request.orderId());
        if (inventories.isEmpty()) {
            throw new BusinessException(InventoryErrorCode.RESERVATION_NOT_FOUND);
        }
        int count = 0;
        int quantity = 0;
        for (Inventory inventory : inventories) {
            for (InventoryReservation reservation : inventory.getReservations()) {
                if (!reservation.getOrderId().equals(request.orderId())) {
                    continue;
                }
                if (reservation.getStatus() != InventoryReservationStatus.RESERVED) {
                    throw new BusinessException(InventoryErrorCode.RESERVATION_ALREADY_FINISHED);
                }
                inventory.confirmReservation(reservation);
                count++;
                quantity += reservation.getQuantity();
            }
        }
        if (count == 0) {
            throw new BusinessException(InventoryErrorCode.RESERVATION_NOT_FOUND);
        }
        return new ConfirmInventoryReservationRes(count, quantity);
    }
}
