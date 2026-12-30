package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.GetOrderReservationStatusApi;
import com.ecommerce.project.inventory.api.request.GetOrderReservationStatusReq;

import com.ecommerce.project.order.api.GetPaymentOrderApi;
import com.ecommerce.project.order.api.request.GetPaymentOrderReq;
import com.ecommerce.project.order.api.response.PaymentOrderStatus;
import com.ecommerce.project.payment.internal.application.command.CreatePaymentCommand;
import com.ecommerce.project.payment.internal.application.result.CreatePaymentResult;
import com.ecommerce.project.payment.internal.application.usecase.CreatePaymentUseCase;
import com.ecommerce.project.payment.internal.domain.Payment;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import com.ecommerce.project.payment.internal.exception.PaymentException;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import com.ecommerce.project.user.api.AuthorizeBuyerApi;
import com.ecommerce.project.user.api.request.AuthorizeBuyerReq;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CreatePaymentUseCaseImpl implements CreatePaymentUseCase {
    private final AuthorizeBuyerApi buyers;
    private final GetPaymentOrderApi orders;
    private final PaymentRepository payments;
    private final Clock clock;
    private final GetOrderReservationStatusApi reservations;

    @Override
    @Transactional
    public CreatePaymentResult execute(CreatePaymentCommand command) {
        if (!buyers.execute(new AuthorizeBuyerReq(command.buyerId())).authorized()) {
            throw new BusinessException(PaymentException.FORBIDDEN);
        }
        var order = orders.execute(new GetPaymentOrderReq(command.orderId()));
        if (!order.buyerId().equals(command.buyerId())) {
            throw new BusinessException(PaymentException.FORBIDDEN);
        }
        var all = payments.findByOrderIdOrderByIdAsc(order.orderId());
        var now = LocalDateTime.now(clock);
        if (order.status() != PaymentOrderStatus.ACCEPTED || order.totalAmount() != command.amount()
                || !order.expiresAt().isAfter(now)
                || all.stream().anyMatch(p -> p.getStatus() == PaymentStatus.DONE
                    || p.getStatus() == PaymentStatus.IN_PROGRESS || p.getStatus() == PaymentStatus.UNKNOWN)) {
            throw new BusinessException(PaymentException.CONFLICT);
        }
        var payment = Payment.of(order.orderId(), command.amount(), UUID.randomUUID().toString(),
                UUID.randomUUID().toString(), now, order.expiresAt());
        try {
            payment = payments.saveAndFlush(payment);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(PaymentException.STORAGE_CONFLICT);
        }
        if (!reservations.execute(new GetOrderReservationStatusReq(order.orderId(), order.items().stream()
                .map(item -> new GetOrderReservationStatusReq.Item(item.orderItemId(), item.variantId(), item.quantity())).toList())).reserved()) {
            throw new BusinessException(PaymentException.CONFLICT);
        }
        return new CreatePaymentResult(payment.getId(), payment.getOrderId(), payment.getAmount(),
                payment.getStatus(), payment.getPgOrderId(), payment.getExpiresAt());
    }
}
