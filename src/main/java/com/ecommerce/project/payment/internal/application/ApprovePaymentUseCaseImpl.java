package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.ConfirmInventoryReservationApi;
import com.ecommerce.project.inventory.api.GetOrderReservationStatusApi;
import com.ecommerce.project.inventory.api.ReleaseInventoryReservationApi;
import com.ecommerce.project.inventory.api.request.ConfirmInventoryReservationReq;
import com.ecommerce.project.inventory.api.request.GetOrderReservationStatusReq;
import com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq;
import com.ecommerce.project.order.api.CancelOrderByPaymentApi;
import com.ecommerce.project.order.api.ExpireOrderByPaymentApi;
import com.ecommerce.project.order.api.GetPaymentOrderApi;
import com.ecommerce.project.order.api.request.CancelOrderByPaymentReq;
import com.ecommerce.project.order.api.request.ExpireOrderByPaymentReq;
import com.ecommerce.project.order.api.request.GetPaymentOrderReq;
import com.ecommerce.project.order.api.response.GetPaymentOrderRes;
import com.ecommerce.project.order.api.response.PaymentOrderStatus;
import com.ecommerce.project.payment.internal.application.command.ApprovePaymentCommand;
import com.ecommerce.project.payment.internal.application.result.ApprovePaymentResult;
import com.ecommerce.project.payment.internal.application.result.PaymentProcessingResult;
import com.ecommerce.project.payment.internal.domain.Payment;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import com.ecommerce.project.payment.internal.exception.PaymentException;
import com.ecommerce.project.payment.internal.infra.response.PgPaymentRes;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import com.ecommerce.project.user.api.AuthorizeBuyerApi;
import com.ecommerce.project.user.api.request.AuthorizeBuyerReq;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ApprovePaymentUseCaseImpl {

    private final AuthorizeBuyerApi authorizeBuyerApi;
    private final GetPaymentOrderApi getPaymentOrderApi;
    private final CancelOrderByPaymentApi cancelOrderByPaymentApi;
    private final ExpireOrderByPaymentApi expireOrderByPaymentApi;
    private final ConfirmInventoryReservationApi confirmInventoryReservationApi;
    private final ReleaseInventoryReservationApi releaseInventoryReservationApi;
    private final PaymentRepository paymentRepository;
    private final Clock clock;
    private final GetOrderReservationStatusApi getOrderReservationStatusApi;

    public record Start(
            PaymentProcessingResult processing,
            ApprovePaymentResult existing
    ) {
    }

    @Transactional
    public Start startApproval(final ApprovePaymentCommand command) {
        if (!authorizeBuyerApi.execute(new AuthorizeBuyerReq(command.buyerId())).authorized()) {
            throw new BusinessException(PaymentException.FORBIDDEN);
        }
        Long orderId = paymentRepository.findOrderIdByPaymentId(command.paymentId())
                .orElseThrow(() -> new BusinessException(PaymentException.NOT_FOUND));
        var order = getPaymentOrderApi.execute(new GetPaymentOrderReq(orderId));
        if (!Objects.equals(order.buyerId(), command.buyerId())) {
            throw new BusinessException(PaymentException.FORBIDDEN);
        }
        var orderPayments = paymentRepository.findByOrderIdOrderByIdAsc(orderId);
        var payment = orderPayments.stream()
                .filter(candidate -> Objects.equals(candidate.getId(), command.paymentId()))
                .findFirst().orElseThrow(() -> new BusinessException(PaymentException.NOT_FOUND));
        if (payment.getStatus() != PaymentStatus.READY) {
            if (!Objects.equals(payment.getPgPaymentKey(), command.pgPaymentKey())) {
                throw new BusinessException(PaymentException.CONFLICT);
            }
            return new Start(null, result(payment));
        }
        var now = LocalDateTime.now(clock);
        ensureApprovalAllowed(order, payment, orderPayments, now);
        payment.startApproval(command.pgPaymentKey(), now);
        paymentRepository.flush();
        ensureInventoryReserved(order);
        return new Start(new PaymentProcessingResult(payment.getId(), orderId, payment.getAmount(),
                payment.getPgPaymentKey(), payment.getPgOrderId(), payment.getPgApprovalIdempotencyKey()), null);
    }

    @Transactional
    public ApprovePaymentResult applyResult(final PaymentProcessingResult processing, final PgPaymentRes pg) {
        var payment = lock(processing);
        if (pg == null || !Objects.equals(payment.getPgPaymentKey(), pg.pgPaymentKey())
                || !Objects.equals(payment.getPgOrderId(), pg.pgOrderId())
                || payment.getAmount() != pg.amount()) {
            throw new BusinessException(PaymentException.RESULT_MISMATCH);
        }
        var orderPayments = paymentRepository.findByOrderIdOrderByIdAsc(processing.orderId());
        boolean endsUnsuccessfully = pg.status() == PgPaymentRes.Status.EXPIRED
                || pg.status() == PgPaymentRes.Status.FINAL_FAILURE;
        if (endsUnsuccessfully && hasBlockingPayment(orderPayments, payment)) {
            return result(payment);
        }
        var status = payment.getStatus();
        if (isFinal(status)) {
            ensureCompatibleResult(status, pg.status());
            return result(payment);
        }
        switch (pg.status()) {
            case SUCCESS -> {
                atStage("completePayment", () -> {
                    payment.complete();
                    paymentRepository.flush();
                });
                atStage("confirmInventory", () -> confirmInventoryReservationApi.execute(
                        new ConfirmInventoryReservationReq(processing.orderId())));
            }
            case FINAL_FAILURE -> {
                payment.abort();
                atStage("cancelOrder", () -> cancelOrderByPaymentApi.execute(
                        new CancelOrderByPaymentReq(processing.orderId())));
                atStage("releaseInventory", () -> releaseInventoryReservationApi.execute(
                        new ReleaseInventoryReservationReq(processing.orderId())));
            }
            case EXPIRED -> {
                payment.expireByPgConfirmation();
                var order = getPaymentOrderApi.execute(new GetPaymentOrderReq(processing.orderId()));
                var now = LocalDateTime.now(clock);
                if (order.status() == PaymentOrderStatus.ACCEPTED && !now.isBefore(order.expiresAt())) {
                    atStage("expireOrder", () -> expireOrderByPaymentApi.execute(new ExpireOrderByPaymentReq(processing.orderId(), now)));
                    atStage("releaseInventory", () -> releaseInventoryReservationApi.execute(new ReleaseInventoryReservationReq(processing.orderId())));
                }
            }
            case UNKNOWN -> {
                if (status == PaymentStatus.IN_PROGRESS) {
                    payment.markUnknown();
                }
            }
            case IN_PROGRESS -> { }
        }
        return result(payment);
    }

    @Transactional
    public ApprovePaymentResult markUnknown(final PaymentProcessingResult processing) {
        var payment = lock(processing);
        if (payment.getStatus() == PaymentStatus.IN_PROGRESS) {
            payment.markUnknown();
        }
        return result(payment);
    }

    static final class FailureStage extends RuntimeException {
        FailureStage(final String stage) {
            super(stage, null, false, false);
        }
    }

    private void atStage(final String stage, final Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            ex.addSuppressed(new FailureStage(stage));
            throw ex;
        }
    }

    private void ensureApprovalAllowed(final GetPaymentOrderRes order, final Payment payment,
            final List<Payment> orderPayments, final LocalDateTime now) {
        if (order.status() != PaymentOrderStatus.ACCEPTED
                || order.totalAmount() != payment.getAmount()
                || !order.expiresAt().isAfter(now)
                || !payment.getExpiresAt().isAfter(now)
                || hasBlockingPayment(orderPayments, payment)) {
            throw new BusinessException(PaymentException.CONFLICT);
        }
    }

    private boolean hasBlockingPayment(final List<Payment> orderPayments, final Payment payment) {
        return orderPayments.stream()
                .filter(candidate -> !Objects.equals(candidate.getId(), payment.getId()))
                .anyMatch(candidate -> candidate.getStatus() == PaymentStatus.IN_PROGRESS
                        || candidate.getStatus() == PaymentStatus.UNKNOWN
                        || candidate.getStatus() == PaymentStatus.DONE);
    }

    private boolean isFinal(final PaymentStatus status) {
        return status == PaymentStatus.DONE || status == PaymentStatus.ABORTED
                || status == PaymentStatus.EXPIRED;
    }

    private void ensureCompatibleResult(final PaymentStatus status, final PgPaymentRes.Status pgStatus) {
        boolean sameResult = (status == PaymentStatus.DONE && pgStatus == PgPaymentRes.Status.SUCCESS)
                || (status == PaymentStatus.ABORTED && pgStatus == PgPaymentRes.Status.FINAL_FAILURE)
                || (status == PaymentStatus.EXPIRED && pgStatus == PgPaymentRes.Status.EXPIRED);
        boolean pendingResult = pgStatus == PgPaymentRes.Status.UNKNOWN
                || pgStatus == PgPaymentRes.Status.IN_PROGRESS;
        if (!sameResult && !pendingResult) {
            throw new BusinessException(PaymentException.CONFLICT);
        }
    }

    private Payment lock(final PaymentProcessingResult processing) {
        getPaymentOrderApi.execute(new GetPaymentOrderReq(processing.orderId()));
        return paymentRepository.findByOrderIdOrderByIdAsc(processing.orderId()).stream()
                .filter(payment -> Objects.equals(payment.getId(), processing.paymentId()))
                .findFirst().orElseThrow(() -> new BusinessException(PaymentException.NOT_FOUND));
    }

    private ApprovePaymentResult result(final Payment payment) {
        return new ApprovePaymentResult(payment.getId(), payment.getOrderId(),
                payment.getAmount(), payment.getStatus());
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
