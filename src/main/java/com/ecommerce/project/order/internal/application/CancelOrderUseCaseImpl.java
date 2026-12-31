package com.ecommerce.project.order.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.ReleaseInventoryReservationApi;
import com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq;
import com.ecommerce.project.order.internal.application.command.CancelOrderCommand;
import com.ecommerce.project.order.internal.application.result.CancelOrderResult;
import com.ecommerce.project.order.internal.application.usecase.CancelOrderUseCase;
import com.ecommerce.project.order.internal.domain.Order;
import com.ecommerce.project.order.internal.domain.OrderStatus;
import com.ecommerce.project.order.internal.exception.OrderErrorCode;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import com.ecommerce.project.payment.api.PrepareOrderTerminationApi;
import com.ecommerce.project.payment.api.request.PrepareOrderTerminationReq;
import com.ecommerce.project.user.api.AuthorizeBuyerApi;
import com.ecommerce.project.user.api.request.AuthorizeBuyerReq;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

@Service
@Validated
@RequiredArgsConstructor
public class CancelOrderUseCaseImpl implements CancelOrderUseCase {

    private final OrderRepository orderRepository;
    private final AuthorizeBuyerApi authorizeBuyerApi;
    private final PrepareOrderTerminationApi payment;
    private final ReleaseInventoryReservationApi releaseInventoryReservationApi;
    private final Clock clock;

    @Override
    @Transactional
    public CancelOrderResult execute(final CancelOrderCommand command) {
        validateCommand(command); // 입력 확인
        authorizeBuyer(command); // 구매자 권한 확인
        Order order = findOrder(command); // 주문 잠금 조회
        ensureCancelable(order, command); // 소유권과 상태 확인
        order.getItems(); // 같은 트랜잭션에서 항목 로딩
        preparePayment(order); // 결제 종료 준비
        order.cancel(); // 주문 취소
        releaseInventory(order); // 재고 예약 해제
        return toResult(order); // 결과 변환
    }

    private void validateCommand(final CancelOrderCommand command) {
        if (command == null || command.buyerId() == null || command.buyerId() <= 0 || command.orderCode() == null) {
            throw new BusinessException(OrderErrorCode.INVALID_REQUEST);
        }
    }

    private void authorizeBuyer(final CancelOrderCommand command) {
        var authorization = authorizeBuyerApi.execute(new AuthorizeBuyerReq(command.buyerId()));
        if (authorization == null || !authorization.authorized()) {
            throw new BusinessException(OrderErrorCode.BUYER_NOT_AUTHORIZED);
        }
    }

    private Order findOrder(final CancelOrderCommand command) {
        return orderRepository.findByOrderCode(command.orderCode())
                .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
    }

    private void ensureCancelable(final Order order, final CancelOrderCommand command) {
        if (!order.getBuyerId().equals(command.buyerId())) {
            throw new BusinessException(OrderErrorCode.ORDER_NOT_OWNED);
        }
        if (order.getStatus() != OrderStatus.ACCEPTED) {
            throw new BusinessException(OrderErrorCode.ORDER_CANNOT_CANCEL);
        }
    }

    private void preparePayment(final Order order) {
        var preparation = payment.prepare(new PrepareOrderTerminationReq(
                order.getId(), PrepareOrderTerminationReq.Purpose.CANCEL, LocalDateTime.now(clock), order.getExpiresAt()));
        if (!preparation.allowed()) {
            throw new BusinessException(OrderErrorCode.ORDER_CANNOT_CANCEL);
        }
    }

    private void releaseInventory(final Order order) {
        releaseInventoryReservationApi.execute(new ReleaseInventoryReservationReq(order.getId()));
    }

    private CancelOrderResult toResult(final Order order) {
        return new CancelOrderResult(order.getOrderCode(), order.getStatus());
    }
}
