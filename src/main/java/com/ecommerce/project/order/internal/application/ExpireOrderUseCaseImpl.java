package com.ecommerce.project.order.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.ReleaseInventoryReservationApi;
import com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq;
import com.ecommerce.project.order.internal.application.command.ExpireOrderCommand;
import com.ecommerce.project.order.internal.application.result.ExpireOrderResult;
import com.ecommerce.project.order.internal.application.usecase.ExpireOrderUseCase;
import com.ecommerce.project.order.internal.domain.Order;
import com.ecommerce.project.order.internal.domain.OrderStatus;
import com.ecommerce.project.order.internal.exception.OrderErrorCode;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import com.ecommerce.project.payment.api.PrepareOrderTerminationApi;
import com.ecommerce.project.payment.api.request.PrepareOrderTerminationReq;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class ExpireOrderUseCaseImpl implements ExpireOrderUseCase {

    private final OrderRepository orderRepository;
    private final PrepareOrderTerminationApi payment;
    private final ReleaseInventoryReservationApi releaseInventoryReservationApi;

    @Override
    @Transactional
    public ExpireOrderResult execute(final ExpireOrderCommand command) {
        validateCommand(command); // 입력 확인
        Order order = findOrder(command); // 주문 잠금 조회
        if (!isEligible(order, command)) { // 만료 조건 확인
            return toResult(true);
        }
        if (!preparePayment(order, command)) { // 결제 종료 준비
            return toResult(true);
        }
        order.expire(command.currentTime()); // 주문 만료
        releaseInventory(order); // 예약 해제
        return toResult(false); // 결과 변환
    }

    private void validateCommand(final ExpireOrderCommand command) {
        if (command == null || command.orderId() == null || command.orderId() <= 0 || command.currentTime() == null) {
            throw new BusinessException(OrderErrorCode.INVALID_REQUEST);
        }
    }

    private Order findOrder(final ExpireOrderCommand command) {
        return orderRepository.findLockedById(command.orderId())
                .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
    }

    private boolean isEligible(final Order order, final ExpireOrderCommand command) {
        return order.getStatus() == OrderStatus.ACCEPTED && !command.currentTime().isBefore(order.getExpiresAt());
    }

    private boolean preparePayment(final Order order, final ExpireOrderCommand command) {
        return payment.prepare(new PrepareOrderTerminationReq(order.getId(), PrepareOrderTerminationReq.Purpose.EXPIRE,
                command.currentTime(), order.getExpiresAt())).allowed();
    }

    private void releaseInventory(final Order order) {
        releaseInventoryReservationApi.execute(new ReleaseInventoryReservationReq(order.getId()));
    }

    private ExpireOrderResult toResult(final boolean skipped) {
        return new ExpireOrderResult(skipped);
    }
}
