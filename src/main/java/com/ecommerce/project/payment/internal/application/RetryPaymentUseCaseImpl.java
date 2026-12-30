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
    private final AuthorizeBuyerApi buyers;
    private final GetPaymentOrderApi orders;
    private final PaymentRepository payments;
    private final Clock clock;
    private final GetOrderReservationStatusApi reservations;

    @Override
    @Transactional
    public RetryPaymentResult execute(RetryPaymentCommand command) {
        authorizeBuyer(command.buyerId());
        Long orderId = payments.findOrderIdByPaymentId(command.paymentId())
                .orElseThrow(() -> new BusinessException(PaymentException.NOT_FOUND));
        // 주문을 먼저 잠가 승인 결과 반영과 동일한 순서를 유지한다.
        var order = orders.execute(new GetPaymentOrderReq(orderId));
        ensureOwner(order, command.buyerId());
        var siblings = payments.findByOrderIdOrderByIdAsc(orderId);
        var original = findOriginal(siblings, command.paymentId());
        var now = LocalDateTime.now(clock);
        ensureRetryAllowed(original, siblings, order, now);
        var payment = saveNewPayment(order, now);
        if (!reservations.execute(new GetOrderReservationStatusReq(order.orderId(), order.items().stream()
                .map(item -> new GetOrderReservationStatusReq.Item(item.orderItemId(), item.variantId(), item.quantity())).toList())).reserved()) {
            throw new BusinessException(PaymentException.CONFLICT);
        }
        return new RetryPaymentResult(payment.getId(), payment.getPgOrderId(),
                payment.getAmount(), payment.getExpiresAt());
    }

    private void authorizeBuyer(Long buyerId) {
        if (!buyers.execute(new AuthorizeBuyerReq(buyerId)).authorized()) {
            throw new BusinessException(PaymentException.FORBIDDEN);
        }
    }

    private void ensureOwner(GetPaymentOrderRes order, Long buyerId) {
        if (!Objects.equals(order.buyerId(), buyerId)) {
            throw new BusinessException(PaymentException.FORBIDDEN);
        }
    }

    private Payment findOriginal(List<Payment> siblings, Long paymentId) {
        return siblings.stream().filter(payment -> Objects.equals(payment.getId(), paymentId))
                .findFirst().orElseThrow(() -> new BusinessException(PaymentException.NOT_FOUND));
    }

    private void ensureRetryAllowed(Payment original, List<Payment> siblings,
            GetPaymentOrderRes order, LocalDateTime now) {
        if ((original.getStatus() != PaymentStatus.EXPIRED && original.getStatus() != PaymentStatus.ABORTED)
                || order.status() != PaymentOrderStatus.ACCEPTED || !order.expiresAt().isAfter(now)
                || siblings.stream().anyMatch(this::preventsRetry)) {
            throw new BusinessException(PaymentException.CONFLICT);
        }
    }

    private boolean preventsRetry(Payment payment) {
        return payment.getStatus() == PaymentStatus.DONE
                || payment.getStatus() == PaymentStatus.IN_PROGRESS
                || payment.getStatus() == PaymentStatus.UNKNOWN;
    }

    private Payment saveNewPayment(GetPaymentOrderRes order, LocalDateTime now) {
        var payment = Payment.of(order.orderId(), order.totalAmount(), UUID.randomUUID().toString(),
                UUID.randomUUID().toString(), now, order.expiresAt());
        try {
            return payments.saveAndFlush(payment);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(PaymentException.STORAGE_CONFLICT);
        }
    }
}
