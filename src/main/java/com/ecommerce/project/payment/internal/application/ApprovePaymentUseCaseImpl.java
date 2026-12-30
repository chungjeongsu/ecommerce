package com.ecommerce.project.payment.internal.application;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.GetOrderReservationStatusApi;
import com.ecommerce.project.inventory.api.request.GetOrderReservationStatusReq;

import com.ecommerce.project.inventory.api.ConfirmInventoryReservationApi;
import com.ecommerce.project.inventory.api.ReleaseInventoryReservationApi;
import com.ecommerce.project.inventory.api.request.ConfirmInventoryReservationReq;
import com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq;
import com.ecommerce.project.order.api.*;
import com.ecommerce.project.order.api.request.*;
import com.ecommerce.project.order.api.response.PaymentOrderStatus;
import com.ecommerce.project.payment.internal.application.command.ApprovePaymentCommand;
import com.ecommerce.project.payment.internal.application.result.*;
import com.ecommerce.project.payment.internal.domain.*;
import com.ecommerce.project.payment.internal.exception.PaymentException;
import com.ecommerce.project.payment.internal.infra.response.PgPaymentRes;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import com.ecommerce.project.user.api.AuthorizeBuyerApi;
import com.ecommerce.project.user.api.request.AuthorizeBuyerReq;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ApprovePaymentUseCaseImpl {
    private final AuthorizeBuyerApi buyers;
    private final GetPaymentOrderApi orders;
    private final CancelOrderByPaymentApi cancelled;
    private final ExpireOrderByPaymentApi expired;
    private final ConfirmInventoryReservationApi confirm;
    private final ReleaseInventoryReservationApi release;
    private final PaymentRepository payments;
    private final Clock clock;
    private final GetOrderReservationStatusApi reservations;

    public record Start(PaymentProcessingResult processing, ApprovePaymentResult existing) {}

    @Transactional
    public Start startApproval(ApprovePaymentCommand command) {
        if (!buyers.execute(new AuthorizeBuyerReq(command.buyerId())).authorized()) throw new BusinessException(PaymentException.FORBIDDEN);
        Long orderId = payments.findOrderIdByPaymentId(command.paymentId()).orElseThrow(() -> new BusinessException(PaymentException.NOT_FOUND));
        var order = orders.execute(new GetPaymentOrderReq(orderId));
        if (!Objects.equals(order.buyerId(), command.buyerId())) throw new BusinessException(PaymentException.FORBIDDEN);
        var all = payments.findByOrderIdOrderByIdAsc(orderId);
        var payment = all.stream().filter(p -> Objects.equals(p.getId(), command.paymentId())).findFirst().orElseThrow(() -> new BusinessException(PaymentException.NOT_FOUND));
        if (payment.getStatus() != PaymentStatus.READY) {
            if (!Objects.equals(payment.getPgPaymentKey(), command.pgPaymentKey())) throw new BusinessException(PaymentException.CONFLICT);
            return new Start(null, result(payment));
        }
        var now = LocalDateTime.now(clock);
        if (order.status() != PaymentOrderStatus.ACCEPTED || order.totalAmount() != payment.getAmount() || !order.expiresAt().isAfter(now) || !payment.getExpiresAt().isAfter(now)
                || all.stream().anyMatch(p -> !Objects.equals(p.getId(), payment.getId()) && (p.getStatus() == PaymentStatus.IN_PROGRESS || p.getStatus() == PaymentStatus.UNKNOWN || p.getStatus() == PaymentStatus.DONE))) throw new BusinessException(PaymentException.CONFLICT);
        payment.startApproval(command.pgPaymentKey(), now);
        payments.flush();
        if (!reservations.execute(new GetOrderReservationStatusReq(order.orderId(), order.items().stream()
                .map(item -> new GetOrderReservationStatusReq.Item(item.orderItemId(), item.variantId(), item.quantity())).toList())).reserved()) {
            throw new BusinessException(PaymentException.CONFLICT);
        }
        return new Start(new PaymentProcessingResult(payment.getId(), orderId, payment.getAmount(), payment.getPgPaymentKey(), payment.getPgOrderId(), payment.getPgApprovalIdempotencyKey()), null);
    }

    @Transactional
    public ApprovePaymentResult applyResult(PaymentProcessingResult processing, PgPaymentRes pg) {
        var payment = lock(processing);
        if (pg == null || !Objects.equals(payment.getPgPaymentKey(), pg.pgPaymentKey()) || !Objects.equals(payment.getPgOrderId(), pg.pgOrderId()) || payment.getAmount() != pg.amount()) throw new BusinessException(PaymentException.RESULT_MISMATCH);
        var all = payments.findByOrderIdOrderByIdAsc(processing.orderId());
        if (pg != null && (pg.status() == PgPaymentRes.Status.EXPIRED || pg.status() == PgPaymentRes.Status.FINAL_FAILURE)
                && all.stream().anyMatch(p -> !Objects.equals(p.getId(), payment.getId())
                    && (p.getStatus() == PaymentStatus.IN_PROGRESS || p.getStatus() == PaymentStatus.UNKNOWN || p.getStatus() == PaymentStatus.DONE))) return result(payment);
        var status = payment.getStatus();
        if (status == PaymentStatus.DONE || status == PaymentStatus.ABORTED || status == PaymentStatus.EXPIRED) {
            if ((status == PaymentStatus.DONE && pg.status() == PgPaymentRes.Status.SUCCESS) || (status == PaymentStatus.ABORTED && pg.status() == PgPaymentRes.Status.FINAL_FAILURE) || (status == PaymentStatus.EXPIRED && pg.status() == PgPaymentRes.Status.EXPIRED)) return result(payment);
            if (pg.status() == PgPaymentRes.Status.UNKNOWN || pg.status() == PgPaymentRes.Status.IN_PROGRESS) return result(payment);
            throw new BusinessException(PaymentException.CONFLICT);
        }
        switch (pg.status()) {
            case SUCCESS -> { atStage("completePayment", () -> { payment.complete(); payments.flush(); }); atStage("confirmInventory", () -> confirm.execute(new ConfirmInventoryReservationReq(processing.orderId()))); }
            case FINAL_FAILURE -> { payment.abort(); atStage("cancelOrder", () -> cancelled.execute(new CancelOrderByPaymentReq(processing.orderId()))); atStage("releaseInventory", () -> release.execute(new ReleaseInventoryReservationReq(processing.orderId()))); }
            case EXPIRED -> {
                payment.expireByPgConfirmation();
                var order = orders.execute(new GetPaymentOrderReq(processing.orderId()));
                var now = LocalDateTime.now(clock);
                if (order.status() == PaymentOrderStatus.ACCEPTED && !now.isBefore(order.expiresAt())) {
                    atStage("expireOrder", () -> expired.execute(new ExpireOrderByPaymentReq(processing.orderId(), now)));
                    atStage("releaseInventory", () -> release.execute(new ReleaseInventoryReservationReq(processing.orderId())));
                }
            }
            case UNKNOWN -> { if (status == PaymentStatus.IN_PROGRESS) payment.markUnknown(); }
            case IN_PROGRESS -> { }
        }
        return result(payment);
    }

    @Transactional
    public ApprovePaymentResult markUnknown(PaymentProcessingResult processing) {
        var payment = lock(processing);
        if (payment.getStatus() == PaymentStatus.IN_PROGRESS) payment.markUnknown();
        return result(payment);
    }
    static final class FailureStage extends RuntimeException {
        FailureStage(String stage) { super(stage, null, false, false); }
    }

    private void atStage(String stage, Runnable action) {
        try { action.run(); }
        catch (RuntimeException ex) { ex.addSuppressed(new FailureStage(stage)); throw ex; }
    }

    private Payment lock(PaymentProcessingResult p) {
        orders.execute(new GetPaymentOrderReq(p.orderId()));
        return payments.findByOrderIdOrderByIdAsc(p.orderId()).stream().filter(x -> Objects.equals(x.getId(), p.paymentId())).findFirst().orElseThrow(() -> new BusinessException(PaymentException.NOT_FOUND));
    }
    private ApprovePaymentResult result(Payment p) { return new ApprovePaymentResult(p.getId(), p.getOrderId(), p.getAmount(), p.getStatus()); }
}
