package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.GetOrderReservationStatusApi;
import com.ecommerce.project.inventory.api.request.GetOrderReservationStatusReq;
import com.ecommerce.project.order.api.GetPaymentOrderApi;
import com.ecommerce.project.order.api.request.GetPaymentOrderReq;
import com.ecommerce.project.order.api.response.GetPaymentOrderRes;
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
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CreatePaymentUseCaseImpl implements CreatePaymentUseCase {

    private final AuthorizeBuyerApi authorizeBuyerApi;
    private final GetPaymentOrderApi getPaymentOrderApi;
    private final PaymentRepository paymentRepository;
    private final Clock clock;
    private final GetOrderReservationStatusApi getOrderReservationStatusApi;

    @Override
    @Transactional
    public CreatePaymentResult execute(final CreatePaymentCommand command) {
        if (!authorizeBuyerApi.execute(new AuthorizeBuyerReq(command.buyerId())).authorized()) {
            throw new BusinessException(PaymentException.FORBIDDEN);
        }
        var order = getPaymentOrderApi.execute(new GetPaymentOrderReq(command.orderId()));
        if (!order.buyerId().equals(command.buyerId())) {
            throw new BusinessException(PaymentException.FORBIDDEN);
        }
        var orderPayments = paymentRepository.findByOrderIdOrderByIdAsc(order.orderId());
        var now = LocalDateTime.now(clock);
        ensureCreationAllowed(order, command.amount(), orderPayments, now);
        var payment = saveNewPayment(order, command.amount(), now);
        ensureInventoryReserved(order);
        return new CreatePaymentResult(payment.getId(), payment.getOrderId(), payment.getAmount(),
                payment.getStatus(), payment.getPgOrderId(), payment.getExpiresAt());
    }

    private void ensureCreationAllowed(final GetPaymentOrderRes order, final long amount,
            final List<Payment> orderPayments, final LocalDateTime now) {
        boolean blockedByPayment = orderPayments.stream().anyMatch(payment ->
                payment.getStatus() == PaymentStatus.DONE
                        || payment.getStatus() == PaymentStatus.IN_PROGRESS
                        || payment.getStatus() == PaymentStatus.UNKNOWN);
        if (order.status() != PaymentOrderStatus.ACCEPTED || order.totalAmount() != amount
                || !order.expiresAt().isAfter(now) || blockedByPayment) {
            throw new BusinessException(PaymentException.CONFLICT);
        }
    }

    private Payment saveNewPayment(final GetPaymentOrderRes order, final long amount,
            final LocalDateTime now) {
        var payment = Payment.of(order.orderId(), amount, UUID.randomUUID().toString(),
                UUID.randomUUID().toString(), now, order.expiresAt());
        try {
            return paymentRepository.saveAndFlush(payment);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(PaymentException.STORAGE_CONFLICT);
        }
    }

    private void ensureInventoryReserved(final GetPaymentOrderRes order) {
        var items = order.items().stream()
                .map(item -> new GetOrderReservationStatusReq.Item(
                        item.orderItemId(), item.variantId(), item.quantity()))
                .toList();
        var reservationStatus = getOrderReservationStatusApi.execute(
                new GetOrderReservationStatusReq(order.orderId(), items));
        if (!reservationStatus.reserved()) {
            throw new BusinessException(PaymentException.CONFLICT);
        }
    }
}
