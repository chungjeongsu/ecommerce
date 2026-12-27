package com.ecommerce.project.order.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.order.api.MarkOrderPaidApi;
import com.ecommerce.project.order.api.request.MarkOrderPaidReq;
import com.ecommerce.project.order.api.response.MarkOrderPaidRes;
import com.ecommerce.project.order.api.response.PaymentOrderStatus;
import com.ecommerce.project.order.internal.domain.Order;
import com.ecommerce.project.order.internal.exception.OrderException;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MarkOrderPaidApiImpl implements MarkOrderPaidApi {
    private final OrderRepository orderRepository;

    @Override
    @Transactional
    public MarkOrderPaidRes execute(MarkOrderPaidReq request) {
        if (request == null || request.orderId() == null || request.orderId() <= 0) {
            throw new IllegalArgumentException("유효한 주문 요청이 필요합니다.");
        }
        Order order = orderRepository.findByIdForUpdate(request.orderId())
                .orElseThrow(() -> new BusinessException(OrderException.ORDER_NOT_FOUND));
        try {
            order.pay();
        } catch (IllegalStateException exception) {
            throw new BusinessException(OrderException.ORDER_STATE_CONFLICT);
        }
        return new MarkOrderPaidRes(order.getId(), PaymentOrderStatus.valueOf(order.getStatus().name()));
    }
}
