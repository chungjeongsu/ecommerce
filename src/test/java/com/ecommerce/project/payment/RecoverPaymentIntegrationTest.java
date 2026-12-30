package com.ecommerce.project.payment;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.ecommerce.project.payment.internal.application.*;
import com.ecommerce.project.payment.internal.application.command.*;
import com.ecommerce.project.payment.internal.application.result.*;
import com.ecommerce.project.payment.internal.application.usecase.*;
import com.ecommerce.project.payment.internal.infra.client.*;
import com.ecommerce.project.payment.internal.infra.response.*;
import com.ecommerce.project.support.MySqlSpringBootTest;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.*;

@MySqlSpringBootTest
class RecoverPaymentIntegrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired ApprovePaymentUseCase approve;
    @Autowired ApprovePaymentUseCaseImpl impl;
    @Autowired RecoverPaymentUseCase recover;
    @Autowired CreatePaymentUseCase create;
    @Autowired PgClient pg;
    @Autowired PlatformTransactionManager manager;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.ecommerce.project.inventory.api.ReleaseInventoryReservationApi releaseApi;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    Clock clock;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.ecommerce.project.order.api.MarkOrderPaidApi paidApi;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.ecommerce.project.inventory.api.ConfirmInventoryReservationApi confirmApi;
    Long buyer, order, payment;
    String key;
    @BeforeEach void setup() {
        reset(pg, clock);
        String email = UUID.randomUUID() + "@test.com";
        jdbc.update("INSERT INTO users (name,email,password_hash,user_role,user_status) VALUES ('buyer',?,?,'BUYER','ACTIVE')", email, "$2a$10$" + "a".repeat(53));
        buyer = jdbc.queryForObject("SELECT user_id FROM users WHERE email=?", Long.class, email);
        String code = UUID.randomUUID().toString();
        var now = LocalDateTime.now();
        jdbc.update("INSERT INTO orders(order_code,buyer_id,order_status,created_at,expires_at) VALUES (UNHEX(REPLACE(?,'-','')),?,'READY',?,?)", code,buyer,now,now.plusHours(1));
        order = jdbc.queryForObject("SELECT order_id FROM orders WHERE order_code=UNHEX(REPLACE(?,'-',''))",Long.class,code);
        for (int i=0;i<2;i++) {
            long variant = order*100+i;
            jdbc.update("INSERT INTO order_item(order_id,variant_id,product_name,unit_price,quantity) VALUES (?,?,'product',50,1)",order,variant);
            long item = jdbc.queryForObject("SELECT order_item_id FROM order_item WHERE order_id=? AND variant_id=?",Long.class,order,variant);
            jdbc.update("INSERT INTO inventory(variant_id,total_quantity,inventory_status) VALUES (?,10,'ACTIVE')",variant);
            long inventory = jdbc.queryForObject("SELECT inventory_id FROM inventory WHERE variant_id=?",Long.class,variant);
            jdbc.update("INSERT INTO inventory_reservation(inventory_id,order_id,order_item_id,quantity,inventory_reservation_status) VALUES (?,?,?,1,'RESERVED')",inventory,order,item);
        }
        payment = create.execute(new CreatePaymentCommand(buyer,order,100)).paymentId();
        key = "key-"+UUID.randomUUID();
    }

    @ParameterizedTest
    @EnumSource(value=PgPaymentRes.Status.class, names={"SUCCESS", "FINAL_FAILURE", "EXPIRED", "UNKNOWN", "IN_PROGRESS"})
    @DisplayName("복구는 PG 최종 결과를 반영하고 미확정이면 주문과 모든 예약을 유지한다")
    void recoverStates(PgPaymentRes.Status status) {
        // given
        var processing = impl.startApproval(new ApprovePaymentCommand(payment,buyer,key)).processing();
        impl.markUnknown(processing);
        var response = new PgPaymentRes(key, processing.pgOrderId(), 100, status, status.name());
        when(pg.findByPaymentKey(key)).thenAnswer(inv -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return response;
        });
        when(pg.approve(any())).thenAnswer(inv -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat(inv.getArgument(0, com.ecommerce.project.payment.internal.infra.request.PgApprovalReq.class))
                .isEqualTo(new com.ecommerce.project.payment.internal.infra.request.PgApprovalReq(key,processing.pgOrderId(),100,processing.approvalIdempotencyKey()));
            return response;
        });
        if (status == PgPaymentRes.Status.EXPIRED) {
            var deadline = jdbc.queryForObject("SELECT expires_at FROM orders WHERE order_id=?", LocalDateTime.class, order);
            doReturn(deadline.atZone(clock.getZone()).toInstant()).when(clock).instant();
        }
        // when
        var result = recover.execute(new RecoverPaymentCommand(payment));
        // then
        var expected = switch(status) { case SUCCESS -> "DONE"; case FINAL_FAILURE -> "ABORTED"; case EXPIRED -> "EXPIRED"; default -> "UNKNOWN"; };
        assertThat(result.status().name()).isEqualTo(expected);
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order))
            .isEqualTo(switch(status) { case SUCCESS -> "PAID"; case FINAL_FAILURE -> "CANCELLED"; case EXPIRED -> "EXPIRED"; default -> "READY"; });
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order))
            .containsOnly(switch(status) { case SUCCESS -> "CONFIRMED"; case FINAL_FAILURE, EXPIRED -> "RELEASED"; default -> "RESERVED"; });
        if (status == PgPaymentRes.Status.SUCCESS || status == PgPaymentRes.Status.FINAL_FAILURE || status == PgPaymentRes.Status.EXPIRED) verify(pg, never()).approve(any());
    }

    @Test @DisplayName("일반 승인과 중첩 복구가 동시에 실행되어도 재고 예약은 한 번만 확정되고 총량은 보존된다")
    void concurrentRecoveryAndApproval() throws Exception {
        // given
        var called = new CountDownLatch(1);
        var complete = new CountDownLatch(1);
        when(pg.approve(any())).thenAnswer(inv -> {
            var req = inv.getArgument(0, com.ecommerce.project.payment.internal.infra.request.PgApprovalReq.class);
            called.countDown();
            if (!complete.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("timeout");
            return new PgPaymentRes(key,req.pgOrderId(),100,PgPaymentRes.Status.SUCCESS,"DONE");
        });
        when(pg.findByPaymentKey(key)).thenAnswer(inv -> new PgPaymentRes(key,
            jdbc.queryForObject("SELECT pg_order_id FROM payment WHERE payment_id=?",String.class,payment),100,PgPaymentRes.Status.SUCCESS,"DONE"));
        var executor = Executors.newFixedThreadPool(3);
        try {
            var ordinary = executor.submit(() -> approve.execute(new ApprovePaymentCommand(payment,buyer,key)));
            assertThat(called.await(10, TimeUnit.SECONDS)).isTrue();
            // when
            var first = executor.submit(() -> recover.execute(new RecoverPaymentCommand(payment)));
            var second = executor.submit(() -> recover.execute(new RecoverPaymentCommand(payment)));
            assertThat(first.get(10,TimeUnit.SECONDS).status().name()).isEqualTo("DONE");
            assertThat(second.get(10,TimeUnit.SECONDS).status().name()).isEqualTo("DONE");
            complete.countDown();
            assertThat(ordinary.get(10,TimeUnit.SECONDS).status().name()).isEqualTo("DONE");
            // then
            assertThat(jdbc.queryForList("SELECT total_quantity FROM inventory WHERE variant_id IN (SELECT variant_id FROM order_item WHERE order_id=?)",Integer.class,order)).containsExactly(10, 10);
            assertThat(jdbc.queryForList("SELECT i.total_quantity - (SELECT COALESCE(SUM(r.quantity), 0) FROM inventory_reservation r WHERE r.inventory_id=i.inventory_id AND r.inventory_reservation_status IN ('RESERVED','CONFIRMED')) FROM inventory i WHERE i.variant_id IN (SELECT variant_id FROM order_item WHERE order_id=?)", Integer.class, order)).containsExactly(9, 9);
            assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?", String.class, order)).containsExactly("CONFIRMED", "CONFIRMED");
        } finally { complete.countDown(); executor.shutdownNow(); }
    }

    @Test
    @DisplayName("UNKNOWN 복수 복구는 같은 네 값으로 승인을 재요청하고 후속 처리를 한 번만 반영한다")
    void concurrentUnknownRecoveryRetries() throws Exception {
        // given
        var processing = impl.startApproval(new ApprovePaymentCommand(payment, buyer, key)).processing();
        impl.markUnknown(processing);
        var expected = new com.ecommerce.project.payment.internal.infra.request.PgApprovalReq(
                processing.pgPaymentKey(), processing.pgOrderId(), processing.amount(),
                processing.approvalIdempotencyKey());
        var entered = new CountDownLatch(2);
        var respond = new CountDownLatch(1);
        when(pg.findByPaymentKey(key)).thenReturn(
                new PgPaymentRes(key, processing.pgOrderId(), 100, PgPaymentRes.Status.UNKNOWN, "UNKNOWN"));
        when(pg.approve(any())).thenAnswer(inv -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat(inv.getArgument(0,
                    com.ecommerce.project.payment.internal.infra.request.PgApprovalReq.class)).isEqualTo(expected);
            entered.countDown();
            if (!respond.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("approval timeout");
            return new PgPaymentRes(key, processing.pgOrderId(), 100, PgPaymentRes.Status.SUCCESS, "DONE");
        });
        var executor = Executors.newFixedThreadPool(2);
        try {
            // when
            var first = executor.submit(() -> recover.execute(new RecoverPaymentCommand(payment)));
            var second = executor.submit(() -> recover.execute(new RecoverPaymentCommand(payment)));
            assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?", String.class, payment))
                    .isEqualTo("UNKNOWN");
            assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?", String.class, order))
                    .isEqualTo("READY");
            respond.countDown();
            assertThat(first.get(10, TimeUnit.SECONDS).status().name()).isEqualTo("DONE");
            assertThat(second.get(10, TimeUnit.SECONDS).status().name()).isEqualTo("DONE");
            // then
            verify(pg, times(2)).approve(expected);
            verify(paidApi, times(1)).execute(new com.ecommerce.project.order.api.request.MarkOrderPaidReq(order));
            verify(confirmApi, times(1)).execute(
                    new com.ecommerce.project.inventory.api.request.ConfirmInventoryReservationReq(order));
            assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?", String.class, payment))
                    .isEqualTo("DONE");
            assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?", String.class, order))
                    .isEqualTo("PAID");
            assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",
                    String.class, order)).containsExactly("CONFIRMED", "CONFIRMED");
            assertThat(jdbc.queryForList("SELECT total_quantity FROM inventory WHERE variant_id IN "
                    + "(SELECT variant_id FROM order_item WHERE order_id=?)", Integer.class, order)).containsExactly(10, 10);
            assertThat(jdbc.queryForList("SELECT i.total_quantity - (SELECT COALESCE(SUM(r.quantity), 0) FROM inventory_reservation r WHERE r.inventory_id=i.inventory_id AND r.inventory_reservation_status IN ('RESERVED','CONFIRMED')) FROM inventory i WHERE i.variant_id IN (SELECT variant_id FROM order_item WHERE order_id=?)", Integer.class, order)).containsExactly(9, 9);
            assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?", String.class, order)).containsExactly("CONFIRMED", "CONFIRMED");
        } finally {
            respond.countDown();
            executor.shutdownNow();
        }
    }

    @Test @DisplayName("복구 중 예약 해제 실패는 결제 주문 모든 예약을 롤백하고 다음 복구에서 완료한다")
    void rollbackAndRecover() {
        // given
        var processing = impl.startApproval(new ApprovePaymentCommand(payment,buyer,key)).processing();
        var response = new PgPaymentRes(key,processing.pgOrderId(),100,PgPaymentRes.Status.FINAL_FAILURE,"ABORTED");
        when(pg.findByPaymentKey(key)).thenReturn(response);
        doAnswer(inv -> { inv.callRealMethod(); throw new IllegalStateException("release failure"); })
            .when(releaseApi).execute(new com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq(order));
        // when & then
        assertThatThrownBy(() -> recover.execute(new RecoverPaymentCommand(payment))).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?",String.class,payment)).isEqualTo("IN_PROGRESS");
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo("READY");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order)).containsExactly("RESERVED","RESERVED");
        doCallRealMethod().when(releaseApi).execute(new com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq(order));
        assertThat(recover.execute(new RecoverPaymentCommand(payment)).status().name()).isEqualTo("ABORTED");
        verify(pg, never()).approve(any());
    }
    @Autowired FindRecoveryCandidatesUseCase candidates;

    @Test @DisplayName("서로 겹친 Scheduler 실행에서도 PG 성공 결과를 한 번만 반영한다")
    void overlappingSchedulers() throws Exception {
        // given
        var processing = impl.startApproval(new ApprovePaymentCommand(payment,buyer,key)).processing();
        impl.markUnknown(processing);
        when(pg.findByPaymentKey(key)).thenReturn(new PgPaymentRes(key,processing.pgOrderId(),100,PgPaymentRes.Status.SUCCESS,"DONE"));
        var properties = new com.ecommerce.project.payment.internal.config.PaymentProperties(true, 2, Duration.ofMinutes(1), Duration.ofMinutes(5));
        var scheduler = new com.ecommerce.project.payment.internal.presentation.scheduler.RecoverPaymentScheduler(recover, candidates, properties, clock);
        var executor = Executors.newFixedThreadPool(2);
        try {
            // when
            var first = executor.submit(scheduler::recover);
            var second = executor.submit(scheduler::recover);
            first.get(15,TimeUnit.SECONDS);
            second.get(15,TimeUnit.SECONDS);
            // then
            assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?",String.class,payment)).isEqualTo("DONE");
            assertThat(jdbc.queryForList("SELECT total_quantity FROM inventory WHERE variant_id IN (SELECT variant_id FROM order_item WHERE order_id=?)",Integer.class,order)).containsExactly(10, 10);
            assertThat(jdbc.queryForList("SELECT i.total_quantity - (SELECT COALESCE(SUM(r.quantity), 0) FROM inventory_reservation r WHERE r.inventory_id=i.inventory_id AND r.inventory_reservation_status IN ('RESERVED','CONFIRMED')) FROM inventory i WHERE i.variant_id IN (SELECT variant_id FROM order_item WHERE order_id=?)", Integer.class, order)).containsExactly(9, 9);
            assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?", String.class, order)).containsExactly("CONFIRMED", "CONFIRMED");
            verify(pg, never()).approve(any());
        } finally { executor.shutdownNow(); }
    }

}
