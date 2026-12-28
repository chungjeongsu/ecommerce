package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.payment.api.PrepareOrderTerminationApi;
import com.ecommerce.project.payment.api.request.PrepareOrderTerminationReq;
import com.ecommerce.project.payment.api.request.PrepareOrderTerminationReq.Purpose;
import com.ecommerce.project.payment.api.response.PrepareOrderTerminationRes;
import com.ecommerce.project.payment.api.response.PrepareOrderTerminationRes.BlockingReason;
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
    public PrepareOrderTerminationRes prepare(PrepareOrderTerminationReq request) {
        if (request.purpose() == Purpose.EXPIRE && request.currentTime().isBefore(request.orderExpiresAt())) {
            throw new IllegalStateException("주문 기한 전에는 만료할 수 없습니다.");
        }
        List<Payment> payments = paymentRepository.findAllByOrderIdOrderByIdAsc(request.orderId());
        if (payments.stream().anyMatch(p -> p.getStatus() == PaymentStatus.DONE)) {
            return new PrepareOrderTerminationRes(false, BlockingReason.PAYMENT_SUCCESS_REQUIRES_APPLICATION);
        }
        if (payments.stream().anyMatch(p -> p.getStatus() == PaymentStatus.IN_PROGRESS || p.getStatus() == PaymentStatus.UNKNOWN)) {
            return new PrepareOrderTerminationRes(false, BlockingReason.PG_RESULT_REQUIRED);
        }
        if (request.purpose() == Purpose.EXPIRE) {
            payments.stream().filter(p -> p.getStatus() == PaymentStatus.READY)
                    .forEach(p -> p.expireByOrderExpiration(request.currentTime(), request.orderExpiresAt()));
        }
        return new PrepareOrderTerminationRes(true, null);
    }
}
