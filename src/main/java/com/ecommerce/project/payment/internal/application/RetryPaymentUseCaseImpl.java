package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.GetOrderReservationStatusApi;
import com.ecommerce.project.inventory.api.request.GetOrderReservationStatusReq;
import com.ecommerce.project.order.api.GetPaymentOrderApi;
import com.ecommerce.project.order.api.request.GetPaymentOrderReq;
import com.ecommerce.project.order.api.response.GetPaymentOrderRes;
import com.ecommerce.project.order.api.response.PaymentOrderStatus;
import com.ecommerce.project.payment.internal.application.command.RetryPaymentCommand;
import com.ecommerce.project.payment.internal.application.result.RetryPaymentResult;
import com.ecommerce.project.payment.internal.application.usecase.RetryPaymentUseCase;
import com.ecommerce.project.payment.internal.domain.Payment;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import com.ecommerce.project.payment.internal.exception.PaymentException;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import com.ecommerce.project.user.api.AuthorizeBuyerApi;
import com.ecommerce.project.user.api.request.AuthorizeBuyerReq;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class RetryPaymentUseCaseImpl implements RetryPaymentUseCase {

    private final AuthorizeBuyerApi authorizeBuyerApi;
    private final GetPaymentOrderApi getPaymentOrderApi;
    private final PaymentRepository paymentRepository;
    private final Clock clock;
    private final GetOrderReservationStatusApi getOrderReservationStatusApi;

    @Override
    @Transactional
    public RetryPaymentResult execute(final RetryPaymentCommand command) {
        authorizeBuyer(command.buyerId());
        Long orderId = paymentRepository.findOrderIdByPaymentId(command.paymentId())
                .orElseThrow(() -> new BusinessException(PaymentException.NOT_FOUND));
        // 주문을 먼저 잠가 승인 결과 반영과 동일한 순서를 유지한다.
        var order = getPaymentOrderApi.execute(new GetPaymentOrderReq(orderId));
        ensureOwner(order, command.buyerId());
        var orderPayments = paymentRepository.findByOrderIdOrderByIdAsc(orderId);
        var originalPayment = findOriginal(orderPayments, command.paymentId());
        var now = LocalDateTime.now(clock);
        ensureRetryAllowed(originalPayment, orderPayments, order, now);
        var payment = saveNewPayment(order, now);
        ensureInventoryReserved(order);
        return new RetryPaymentResult(payment.getId(), payment.getPgOrderId(),
                payment.getAmount(), payment.getExpiresAt());
    }

    private void authorizeBuyer(final Long buyerId) {
        if (!authorizeBuyerApi.execute(new AuthorizeBuyerReq(buyerId)).authorized()) {
            throw new BusinessException(PaymentException.FORBIDDEN);
        }
    }

    private void ensureOwner(final GetPaymentOrderRes order, final Long buyerId) {
        if (!Objects.equals(order.buyerId(), buyerId)) {
            throw new BusinessException(PaymentException.FORBIDDEN);
        }
    }

    private Payment findOriginal(final List<Payment> orderPayments, final Long paymentId) {
        return orderPayments.stream().filter(payment -> Objects.equals(payment.getId(), paymentId))
                .findFirst().orElseThrow(() -> new BusinessException(PaymentException.NOT_FOUND));
    }

    private void ensureRetryAllowed(final Payment originalPayment, final List<Payment> orderPayments,
            final GetPaymentOrderRes order, final LocalDateTime now) {
        if ((originalPayment.getStatus() != PaymentStatus.EXPIRED && originalPayment.getStatus() != PaymentStatus.ABORTED)
                || order.status() != PaymentOrderStatus.ACCEPTED || !order.expiresAt().isAfter(now)
                || orderPayments.stream().anyMatch(this::preventsRetry)) {
            throw new BusinessException(PaymentException.CONFLICT);
        }
    }

    private boolean preventsRetry(final Payment payment) {
        return payment.getStatus() == PaymentStatus.DONE
                || payment.getStatus() == PaymentStatus.IN_PROGRESS
                || payment.getStatus() == PaymentStatus.UNKNOWN;
    }

    private Payment saveNewPayment(final GetPaymentOrderRes order, final LocalDateTime now) {
        var payment = Payment.of(order.orderId(), order.totalAmount(), UUID.randomUUID().toString(),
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
