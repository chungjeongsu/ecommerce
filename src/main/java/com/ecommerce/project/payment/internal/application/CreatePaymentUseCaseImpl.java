package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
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
        var now = LocalDateTime.now(clock);
        if (order.status() != PaymentOrderStatus.READY || order.totalAmount() != command.amount()
                || !order.expiresAt().isAfter(now)
                || payments.existsByOrderIdAndStatus(order.orderId(), PaymentStatus.DONE)) {
            throw new BusinessException(PaymentException.CONFLICT);
        }
        var payment = Payment.of(order.orderId(), command.amount(), UUID.randomUUID().toString(),
                UUID.randomUUID().toString(), now, order.expiresAt());
        try {
            payment = payments.saveAndFlush(payment);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(PaymentException.STORAGE_CONFLICT);
        }
        return new CreatePaymentResult(payment.getId(), payment.getOrderId(), payment.getAmount(),
                payment.getStatus(), payment.getPgOrderId(), payment.getExpiresAt());
    }
}
