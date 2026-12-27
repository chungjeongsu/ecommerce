package com.ecommerce.project.payment.internal.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.ecommerce.project.payment.internal.application.command.RecoverPaymentCommand;
import com.ecommerce.project.payment.internal.application.result.*;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import com.ecommerce.project.payment.internal.infra.client.PgClient;
import com.ecommerce.project.payment.internal.infra.request.PgApprovalReq;
import com.ecommerce.project.payment.internal.infra.response.PgPaymentRes;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class RecoverPaymentUseCaseTest {
    final RecoverPaymentUseCaseImpl impl = mock(RecoverPaymentUseCaseImpl.class);
    final ApprovePaymentUseCaseImpl approval = mock(ApprovePaymentUseCaseImpl.class);
    final PgClient pg = mock(PgClient.class);
    final RecoverPaymentUseCaseFacade facade = new RecoverPaymentUseCaseFacade(impl, approval, pg);
    final PaymentProcessingResult processing = new PaymentProcessingResult(1L, 2L, 100, "key", "order", "idempotency");

    @ParameterizedTest
    @EnumSource(value=PgPaymentRes.Status.class, names={"SUCCESS", "FINAL_FAILURE", "EXPIRED"})
    @DisplayName("PG 최종 결과는 승인 재요청 없이 반영한다")
    void finalResult(PgPaymentRes.Status status) {
        // given
        var snapshot = new RecoverPaymentUseCaseImpl.Snapshot(processing, PaymentStatus.UNKNOWN);
        var response = new PgPaymentRes("key", "order", 100, status, status.name());
        when(impl.prepare(1L)).thenReturn(snapshot);
        when(pg.findByPaymentKey("key")).thenReturn(response);
        when(approval.applyResult(processing, response)).thenReturn(new ApprovePaymentResult(1L, 2L, 100, PaymentStatus.DONE));
        // when
        facade.execute(new RecoverPaymentCommand(1L));
        // then
        verify(pg, never()).approve(any());
        verify(approval).applyResult(processing, response);
    }

    @Test @DisplayName("UNKNOWN은 원래 네 값으로 재요청하며 통신 실패 시 미확정을 유지한다")
    void originalRequest() {
        // given
        var snapshot = new RecoverPaymentUseCaseImpl.Snapshot(processing, PaymentStatus.UNKNOWN);
        when(impl.prepare(1L)).thenReturn(snapshot);
        when(impl.shouldRetry(snapshot, null)).thenReturn(true);
        when(pg.findByPaymentKey("key")).thenThrow(new IllegalStateException());
        when(pg.approve(any())).thenThrow(new IllegalStateException());
        when(approval.markUnknown(processing)).thenReturn(new ApprovePaymentResult(1L, 2L, 100, PaymentStatus.UNKNOWN));
        // when
        var result = facade.execute(new RecoverPaymentCommand(1L));
        // then
        verify(pg).approve(new PgApprovalReq("key", "order", 100, "idempotency"));
        assertThat(result.status()).isEqualTo(PaymentStatus.UNKNOWN);
    }

    @Test @DisplayName("최종 상태 결제는 PG와 후속 처리를 반복하지 않는다")
    void terminal() {
        // given
        when(impl.prepare(1L)).thenReturn(new RecoverPaymentUseCaseImpl.Snapshot(processing, PaymentStatus.DONE));
        // when
        var result = facade.execute(new RecoverPaymentCommand(1L));
        // then
        assertThat(result.status()).isEqualTo(PaymentStatus.DONE);
        verifyNoInteractions(pg, approval);
    }

    @Test @DisplayName("UNKNOWN만 불명확한 조회 결과에 대해 재요청한다")
    void retryPolicy() {
        // given
        var policy = new RecoverPaymentUseCaseImpl(null, null);
        // when & then
        for (var status : PaymentStatus.values()) {
            for (var pgStatus : PgPaymentRes.Status.values()) {
                assertThat(policy.shouldRetry(new RecoverPaymentUseCaseImpl.Snapshot(processing, status),
                    new PgPaymentRes("key", "order", 100, pgStatus, pgStatus.name())))
                    .isEqualTo(status == PaymentStatus.UNKNOWN && (pgStatus == PgPaymentRes.Status.UNKNOWN || pgStatus == PgPaymentRes.Status.IN_PROGRESS));
            }
        }
    }
}
