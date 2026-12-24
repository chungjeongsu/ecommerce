package com.ecommerce.project.order.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.order.api.PrepareOrderPaymentResultApi;
import com.ecommerce.project.order.api.request.PrepareOrderPaymentResultReq;
import com.ecommerce.project.order.api.response.PrepareOrderPaymentResultRes;
import com.ecommerce.project.order.internal.domain.Order;
import com.ecommerce.project.order.internal.exception.OrderErrorCode;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class PrepareOrderPaymentResultApiImpl implements PrepareOrderPaymentResultApi {
    private final OrderRepository repository;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public PrepareOrderPaymentResultRes execute(@NotNull @Valid PrepareOrderPaymentResultReq request) {
        Order order = findOrder(request);
        return toResponse(order);
    }

    private Order findOrder(PrepareOrderPaymentResultReq request) {
        return repository.findLockedById(request.orderId())
                .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
    }

    private PrepareOrderPaymentResultRes toResponse(Order order) {
        var status = switch (order.getStatus()) {
            case READY -> PrepareOrderPaymentResultRes.Status.READY;
            case PAID -> PrepareOrderPaymentResultRes.Status.PAID;
            case CANCELLED -> PrepareOrderPaymentResultRes.Status.CANCELLED;
            case EXPIRED -> PrepareOrderPaymentResultRes.Status.EXPIRED;
        };
        return new PrepareOrderPaymentResultRes(order.getId(), order.getTotalAmount(), status);
    }
}
