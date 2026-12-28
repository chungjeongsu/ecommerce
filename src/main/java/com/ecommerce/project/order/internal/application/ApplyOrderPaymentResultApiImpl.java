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
    private final PrepareOrderPaymentResultApi prepare;
    private final OrderRepository repository;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public ApplyOrderPaymentResultRes execute(@NotNull @Valid ApplyOrderPaymentResultReq request) {
        var current = prepare.execute(new PrepareOrderPaymentResultReq(request.orderId()));
        validateAmount(request, current);
        boolean changed = apply(request, current);
        return new ApplyOrderPaymentResultRes(request.orderId(), ApplyOrderPaymentResultRes.Status.valueOf(request.outcome().name()), changed);
    }

    private void validateAmount(ApplyOrderPaymentResultReq request, PrepareOrderPaymentResultRes current) {
        if (request.outcome() == ApplyOrderPaymentResultReq.Outcome.PAID && request.amount() != current.totalAmount()) {
            throw new BusinessException(OrderErrorCode.PAYMENT_AMOUNT_MISMATCH);
        }
    }

    private boolean apply(ApplyOrderPaymentResultReq request, PrepareOrderPaymentResultRes current) {
        if (current.status().name().equals(request.outcome().name())) return false;
        if (current.status() != PrepareOrderPaymentResultRes.Status.READY) throw new BusinessException(OrderErrorCode.PAYMENT_RESULT_CONFLICT);
        Order order = repository.findById(request.orderId()).orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
        switch (request.outcome()) {
            case PAID -> order.pay();
            case CANCELLED -> order.cancel();
            case EXPIRED -> {
                if (request.confirmedAt().isBefore(order.getExpiresAt())) throw new BusinessException(OrderErrorCode.PAYMENT_RESULT_CONFLICT);
                order.expire(request.confirmedAt());
            }
        }
        return true;
    }
}
