package com.ecommerce.project.inventory.internal.application;

import com.ecommerce.project.inventory.api.GetOrderReservationStatusApi;
import com.ecommerce.project.inventory.api.request.GetOrderReservationStatusReq;
import com.ecommerce.project.inventory.api.response.GetOrderReservationStatusRes;
import com.ecommerce.project.inventory.internal.domain.InventoryReservationStatus;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import java.util.ArrayList;
import java.util.HashSet;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GetOrderReservationStatusApiImpl implements GetOrderReservationStatusApi {

    private final InventoryRepository inventoryRepository;

    @Override
    @Transactional
    public GetOrderReservationStatusRes execute(final GetOrderReservationStatusReq request) {
        if (request == null) {
            throw new IllegalArgumentException("예약 확인 요청은 필수입니다.");
        }
        return checkOrderReservations(request);
    }

    private GetOrderReservationStatusRes checkOrderReservations(final GetOrderReservationStatusReq request) {
        var reservedItems = new ArrayList<GetOrderReservationStatusReq.Item>();
        for (var inventory : inventoryRepository.findAllByOrderIdForUpdateOrderById(request.orderId())) {
            for (var reservation : inventory.getReservations()) {
                if (!request.orderId().equals(reservation.getOrderId())) {
                    continue;
                }
                if (reservation.getStatus() != InventoryReservationStatus.RESERVED) {
                    return new GetOrderReservationStatusRes(false);
                }
                reservedItems.add(new GetOrderReservationStatusReq.Item(reservation.getOrderItemId(),
                        inventory.getVariantId(), reservation.getQuantity()));
            }
        }
        return new GetOrderReservationStatusRes(reservedItems.size() == request.items().size()
                && new HashSet<>(reservedItems).equals(new HashSet<>(request.items())));
    }
}
