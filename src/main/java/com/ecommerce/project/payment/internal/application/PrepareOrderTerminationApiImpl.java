package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.payment.api.PrepareOrderTerminationApi;
import com.ecommerce.project.payment.api.request.PrepareOrderTerminationReq.Purpose;
import com.ecommerce.project.payment.api.request.PrepareOrderTerminationReq;
import com.ecommerce.project.payment.api.response.PrepareOrderTerminationRes.BlockingReason;
import com.ecommerce.project.payment.api.response.PrepareOrderTerminationRes;
import com.ecommerce.project.payment.internal.domain.Payment;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PrepareOrderTerminationApiImpl implements PrepareOrderTerminationApi {

    private final PaymentRepository paymentRepository;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public PrepareOrderTerminationRes prepare(final PrepareOrderTerminationReq request) {
        if (request.purpose() == Purpose.EXPIRE && request.currentTime().isBefore(request.orderExpiresAt())) {
            throw new IllegalStateException("주문 기한 전에는 만료할 수 없습니다.");
        }
        List<Payment> orderPayments = paymentRepository.findAllByOrderIdOrderByIdAsc(request.orderId());
        if (orderPayments.stream().anyMatch(payment -> payment.getStatus() == PaymentStatus.DONE)) {
            return new PrepareOrderTerminationRes(false, BlockingReason.PAYMENT_COMPLETED);
        }
        if (orderPayments.stream().anyMatch(payment -> payment.getStatus() == PaymentStatus.IN_PROGRESS || payment.getStatus() == PaymentStatus.UNKNOWN)) {
            return new PrepareOrderTerminationRes(false, BlockingReason.PG_RESULT_REQUIRED);
        }
        return new PrepareOrderTerminationRes(true, null);
    }
}
