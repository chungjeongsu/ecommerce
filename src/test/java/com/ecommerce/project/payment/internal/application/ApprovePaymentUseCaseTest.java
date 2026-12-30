package com.ecommerce.project.payment.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.ecommerce.project.payment.internal.application.command.ApprovePaymentCommand;
import com.ecommerce.project.payment.internal.application.result.*;
import com.ecommerce.project.payment.internal.domain.PaymentStatus;
import com.ecommerce.project.payment.internal.infra.client.PgClient;
import com.ecommerce.project.payment.internal.infra.request.PgApprovalReq;
import com.ecommerce.project.payment.internal.infra.response.PgPaymentRes;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ApprovePaymentUseCaseTest {
    @Test
    @DisplayName("승인 시작 후 저장된 정보로 PG를 호출하고 결과를 반영한다")
    void approvalCallsPgBeforeApplyingResult() {
        // given
        var impl = mock(ApprovePaymentUseCaseImpl.class);
        var pg = mock(PgClient.class);
        var command = new ApprovePaymentCommand(1L, 2L, "key");
        var processing = new PaymentProcessingResult(1L, 3L, 100, "key", "order", "idem");
        var request = new PgApprovalReq("key", "order", 100, "idem");
        var response = new PgPaymentRes("key", "order", 100, PgPaymentRes.Status.SUCCESS, "DONE");
        var result = new ApprovePaymentResult(1L, 3L, 100, PaymentStatus.DONE);
        when(impl.startApproval(command)).thenReturn(new ApprovePaymentUseCaseImpl.Start(processing, null));
        when(pg.approve(request)).thenReturn(response);
        when(impl.applyResult(processing, response)).thenReturn(result);

        // when
        var actual = new ApprovePaymentUseCaseFacade(impl, pg).execute(command);

        // then
        assertThat(actual).isEqualTo(result);
        var order = inOrder(impl, pg);
        order.verify(impl).startApproval(command);
        order.verify(pg).approve(request);
        order.verify(impl).applyResult(processing, response);
    }
    @Test
    @DisplayName("이미 진행 중인 승인 요청은 PG를 다시 호출하지 않는다")
    void existingApprovalDoesNotCallPg() {
        // given
        var impl = mock(ApprovePaymentUseCaseImpl.class);
        var pg = mock(PgClient.class);
        var command = new ApprovePaymentCommand(1L, 2L, "key");
        var result = new ApprovePaymentResult(1L, 3L, 100, PaymentStatus.IN_PROGRESS);
        when(impl.startApproval(command)).thenReturn(new ApprovePaymentUseCaseImpl.Start(null, result));
        // when
        var actual = new ApprovePaymentUseCaseFacade(impl, pg).execute(command);
        // then
        assertThat(actual).isEqualTo(result);
        verifyNoInteractions(pg);
    }

    @Test
    @DisplayName("PG 응답을 받지 못하면 승인 결과를 불명확 상태로 기록한다")
    void unavailablePgMarksUnknown() {
        // given
        var impl = mock(ApprovePaymentUseCaseImpl.class);
        var pg = mock(PgClient.class);
        var command = new ApprovePaymentCommand(1L, 2L, "key");
        var processing = new PaymentProcessingResult(1L, 3L, 100, "key", "order", "idem");
        var result = new ApprovePaymentResult(1L, 3L, 100, PaymentStatus.UNKNOWN);
        when(impl.startApproval(command)).thenReturn(new ApprovePaymentUseCaseImpl.Start(processing, null));
        when(pg.approve(any(PgApprovalReq.class))).thenThrow(new RuntimeException());
        when(impl.markUnknown(processing)).thenReturn(result);
        // when
        var actual = new ApprovePaymentUseCaseFacade(impl, pg).execute(command);
        // then
        assertThat(actual).isEqualTo(result);
        verify(impl).markUnknown(processing);
    }
    @Test
    @DisplayName("로컬 반영 실패 로그는 식별자 PG 상태 실패 단계를 기록하고 원래 예외를 전달한다")
    void failureLog() {
        // given
        var impl = mock(ApprovePaymentUseCaseImpl.class);
        var pg = mock(PgClient.class);
        var command = new ApprovePaymentCommand(1L, 2L, "key");
        var p = new PaymentProcessingResult(1L, 3L, 100, "key", "order", "secret-idem");
        var response = new PgPaymentRes("key", "order", 100, PgPaymentRes.Status.SUCCESS, "DONE");
        when(impl.startApproval(command)).thenReturn(new ApprovePaymentUseCaseImpl.Start(p, null));
        when(pg.approve(any())).thenReturn(response);
        var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(ApprovePaymentUseCaseFacade.class);
        var appender = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        appender.start(); logger.addAppender(appender);
        try {
            for (var stage : java.util.List.of("completePayment", "confirmInventory", "cancelOrder", "expireOrder", "releaseInventory")) {
                var failure = new IllegalStateException("failure");
                failure.addSuppressed(new ApprovePaymentUseCaseImpl.FailureStage(stage));
                doThrow(failure).when(impl).applyResult(p, response);
                // when & then
                org.assertj.core.api.Assertions.assertThatThrownBy(() -> new ApprovePaymentUseCaseFacade(impl, pg).execute(command)).isSameAs(failure);
                var event = appender.list.getLast();
                assertThat(event.getLevel()).isEqualTo(ch.qos.logback.classic.Level.ERROR);
                assertThat(event.getFormattedMessage()).contains("paymentId=1", "orderId=3", "pgOrderId=order", "pgPaymentKey=key", "pgStatus=SUCCESS", "stage="+stage).doesNotContain("secret-idem");
            }
            verify(impl, never()).markUnknown(any());
        } finally { logger.detachAppender(appender); appender.stop(); }
    }

}
