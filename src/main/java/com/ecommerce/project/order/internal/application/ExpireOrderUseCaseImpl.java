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
    private final OrderRepository repository;
    private final PrepareOrderTerminationApi payment;
    private final ReleaseInventoryReservationApi inventory;

    @Override
    @Transactional
    public ExpireOrderResult execute(ExpireOrderCommand command) {
        validateCommand(command); // 입력 확인
        Order order = findOrder(command); // 주문 잠금 조회
        if (!isEligible(order, command)) return toResult(true); // 만료 조건 확인
        if (!preparePayment(order, command)) return toResult(true); // 결제 종료 준비
        order.expire(command.currentTime()); // 주문 만료
        releaseInventory(order); // 예약 해제
        return toResult(false); // 결과 변환
    }

    private void validateCommand(ExpireOrderCommand command) {
        if (command == null || command.orderId() == null || command.orderId() <= 0 || command.currentTime() == null)
            throw new BusinessException(OrderErrorCode.INVALID_REQUEST);
    }
    private Order findOrder(ExpireOrderCommand command) {
        return repository.findLockedById(command.orderId())
                .orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
    }
    private boolean isEligible(Order order, ExpireOrderCommand command) {
        return order.getStatus() == OrderStatus.ACCEPTED && !command.currentTime().isBefore(order.getExpiresAt());
    }
    private boolean preparePayment(Order order, ExpireOrderCommand command) {
        return payment.prepare(new PrepareOrderTerminationReq(order.getId(), PrepareOrderTerminationReq.Purpose.EXPIRE,
                command.currentTime(), order.getExpiresAt())).allowed();
    }
    private void releaseInventory(Order order) {
        inventory.execute(new ReleaseInventoryReservationReq(order.getId()));
    }
    private ExpireOrderResult toResult(boolean skipped) {
        return new ExpireOrderResult(skipped);
    }
}
