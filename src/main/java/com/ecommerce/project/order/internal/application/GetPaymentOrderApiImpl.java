package com.ecommerce.project.order.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.order.api.GetPaymentOrderApi;
import com.ecommerce.project.order.api.request.GetPaymentOrderReq;
import com.ecommerce.project.order.api.response.GetPaymentOrderRes;
import com.ecommerce.project.order.api.response.PaymentOrderStatus;
import com.ecommerce.project.order.internal.domain.Order;
import com.ecommerce.project.order.internal.exception.OrderException;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class GetPaymentOrderApiImpl implements GetPaymentOrderApi {

    private final OrderRepository orderRepository;

    @Override
    @Transactional
    public GetPaymentOrderRes execute(final GetPaymentOrderReq request) {
        if (request == null || request.orderId() == null || request.orderId() <= 0) {
            throw new IllegalArgumentException("유효한 주문 요청이 필요합니다.");
        }
        Order order = orderRepository.findByIdForUpdate(request.orderId())
                .orElseThrow(() -> new BusinessException(OrderException.ORDER_NOT_FOUND));
        var items = order.getItems().stream()
                .map(item -> new GetPaymentOrderRes.Item(item.getId(), item.getVariantId(), item.getQuantity()))
                .toList();
        return new GetPaymentOrderRes(order.getId(), order.getBuyerId(), order.getTotalAmount(),
                order.getExpiresAt(), PaymentOrderStatus.valueOf(order.getStatus().name()), items);
    }
}
