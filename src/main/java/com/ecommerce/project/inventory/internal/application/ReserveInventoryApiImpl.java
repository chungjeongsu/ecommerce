package com.ecommerce.project.inventory.internal.application;

import com.ecommerce.project.inventory.api.ReserveInventoryApi;
import com.ecommerce.project.inventory.api.request.ReserveInventoryReq;
import com.ecommerce.project.inventory.api.response.ReserveInventoryRes;
import com.ecommerce.project.inventory.internal.application.command.ReserveInventoryCommand;
import com.ecommerce.project.inventory.internal.application.result.ReserveInventoryResult;
import com.ecommerce.project.inventory.internal.application.usecase.ReserveInventoryUseCase;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class ReserveInventoryApiImpl implements ReserveInventoryApi {
    private final ReserveInventoryUseCase reserveInventoryUseCase;

    @Override
    public ReserveInventoryRes execute(final ReserveInventoryReq request) {
        ReserveInventoryResult result = reserveInventoryUseCase.execute(toCommand(request));
        return toResponse(result);
    }

    private ReserveInventoryCommand toCommand(final ReserveInventoryReq request) {
        if (request == null || request.items() == null) {
            throw new IllegalArgumentException("재고 예약 요청은 필수입니다.");
        }
        return new ReserveInventoryCommand(
                request.orderId(),
                request.items().stream()
                        .map(item -> item == null ? null : new ReserveInventoryCommand.OrderItem(
                                item.orderItemId(), item.variantId(), item.quantity()))
                        .toList());
    }

    private ReserveInventoryRes toResponse(final ReserveInventoryResult result) {
        List<ReserveInventoryRes.Shortage> shortages = result.shortages().stream()
                .map(shortage -> new ReserveInventoryRes.Shortage(
                        shortage.variantId(), shortage.requestedQuantity(), shortage.availableQuantity()))
                .toList();
        return new ReserveInventoryRes(result.reserved(), shortages);
    }
}
