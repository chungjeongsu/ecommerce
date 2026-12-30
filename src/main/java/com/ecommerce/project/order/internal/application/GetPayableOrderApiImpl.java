package com.ecommerce.project.order.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.GetOrderReservationStatusApi;
import com.ecommerce.project.inventory.api.request.GetOrderReservationStatusReq;

import com.ecommerce.project.order.api.GetPayableOrderApi;
import com.ecommerce.project.order.api.request.GetPayableOrderReq;
import com.ecommerce.project.order.api.response.GetPayableOrderRes;
import com.ecommerce.project.order.internal.domain.Order;
import com.ecommerce.project.order.internal.domain.OrderStatus;
import com.ecommerce.project.order.internal.exception.OrderErrorCode;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import com.ecommerce.project.user.api.AuthorizeBuyerApi;
import com.ecommerce.project.user.api.request.AuthorizeBuyerReq;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class GetPayableOrderApiImpl implements GetPayableOrderApi {
    private final OrderRepository repository;
    private final AuthorizeBuyerApi users;
    private final Clock clock;
    private final GetOrderReservationStatusApi reservations;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public GetPayableOrderRes execute(@NotNull @Valid GetPayableOrderReq request) {
        authorize(request);
        Order order = findOrder(request);
        ensurePayable(order, request);
        boolean reserved = reservations.execute(new GetOrderReservationStatusReq(order.getId(), order.getItems().stream()
                .map(item -> new GetOrderReservationStatusReq.Item(item.getId(), item.getVariantId(), item.getQuantity())).toList())).reserved();
        return new GetPayableOrderRes(order.getId(), order.getOrderCode(), order.getTotalAmount(), order.getExpiresAt(), reserved);
    }
    private void authorize(GetPayableOrderReq request) {
        var result = users.execute(new AuthorizeBuyerReq(request.buyerId()));
        if (result == null || !result.authorized()) throw new BusinessException(OrderErrorCode.BUYER_NOT_AUTHORIZED);
    }
    private Order findOrder(GetPayableOrderReq request) {
        return repository.findByOrderCode(request.orderCode()).orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
    }
    private void ensurePayable(Order order, GetPayableOrderReq request) {
        if (!order.getBuyerId().equals(request.buyerId())) throw new BusinessException(OrderErrorCode.ORDER_NOT_OWNED);
        if (order.getStatus() != OrderStatus.ACCEPTED || !LocalDateTime.now(clock).isBefore(order.getExpiresAt())) throw new BusinessException(OrderErrorCode.ORDER_NOT_PAYABLE);
    }
}
