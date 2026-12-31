package com.ecommerce.project.order.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.order.api.ApplyOrderPaymentResultApi;
import com.ecommerce.project.order.api.PrepareOrderPaymentResultApi;
import com.ecommerce.project.order.api.request.ApplyOrderPaymentResultReq;
import com.ecommerce.project.order.api.request.PrepareOrderPaymentResultReq;
import com.ecommerce.project.order.api.response.ApplyOrderPaymentResultRes;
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
public class ApplyOrderPaymentResultApiImpl implements ApplyOrderPaymentResultApi {

    private final PrepareOrderPaymentResultApi prepareOrderPaymentResultApi;
    private final OrderRepository orderRepository;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public ApplyOrderPaymentResultRes execute(@NotNull @Valid final ApplyOrderPaymentResultReq request) {
        var current = prepareOrderPaymentResultApi.execute(new PrepareOrderPaymentResultReq(request.orderId()));
        boolean changed = apply(request, current);
        return new ApplyOrderPaymentResultRes(request.orderId(), ApplyOrderPaymentResultRes.Status.valueOf(request.outcome().name()), changed);
    }

    private boolean apply(final ApplyOrderPaymentResultReq request, final PrepareOrderPaymentResultRes current) {
        if (current.status().name().equals(request.outcome().name())) {
            return false;
        }
        if (current.status() != PrepareOrderPaymentResultRes.Status.ACCEPTED) {
            throw new BusinessException(OrderErrorCode.PAYMENT_RESULT_CONFLICT);
        }
        Order order = orderRepository.findById(request.orderId()).orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
        switch (request.outcome()) {
            case CANCELLED -> order.cancel();
            case EXPIRED -> {
                if (request.confirmedAt().isBefore(order.getExpiresAt())) {
                    throw new BusinessException(OrderErrorCode.PAYMENT_RESULT_CONFLICT);
                }
                order.expire(request.confirmedAt());
            }
        }
        return true;
    }
}
