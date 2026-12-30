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
class ExpirePaymentIntegrationTest {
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

    @AfterEach
    void removePaymentCandidates() {
        jdbc.update("DELETE FROM payment WHERE order_id=?", order);
    }

    @Autowired ExpirePaymentUseCase expire;

    @ParameterizedTest
    @EnumSource(value=PgPaymentRes.Status.class)
    @DisplayName("기한 경과 결제는 PG 확정 결과만 반영하며 조회는 트랜잭션 밖에서 수행한다")
    void pgResults(PgPaymentRes.Status status) {
        // given
        var p = impl.startApproval(new ApprovePaymentCommand(payment,buyer,key)).processing();
        var deadline = jdbc.queryForObject("SELECT expires_at FROM orders WHERE order_id=?", LocalDateTime.class, order);
        doReturn(deadline.atZone(clock.getZone()).toInstant()).when(clock).instant();
        when(pg.findByPaymentKey(key)).thenAnswer(inv -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return new PgPaymentRes(key,p.pgOrderId(),100,status,status.name());
        });
        // when
        var result = expire.execute(new ExpirePaymentCommand(payment));
        // then
        assertThat(result.status().name()).isEqualTo(switch(status) {
            case SUCCESS -> "DONE"; case FINAL_FAILURE -> "ABORTED"; case EXPIRED -> "EXPIRED";
            default -> "IN_PROGRESS";
        });
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order))
            .isEqualTo(switch(status) { case SUCCESS -> "PAID"; case FINAL_FAILURE -> "CANCELLED"; case EXPIRED -> "EXPIRED"; default -> "READY"; });
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order))
            .containsOnly(switch(status) { case SUCCESS -> "CONFIRMED"; case FINAL_FAILURE, EXPIRED -> "RELEASED"; default -> "RESERVED"; });
        verify(pg, never()).approve(any());
    }

    @ParameterizedTest
    @EnumSource(value=PgPaymentRes.Status.class, names={"SUCCESS", "FINAL_FAILURE"})
    @DisplayName("다른 결제로 종료된 주문의 READY 결제만 만료하고 주문과 재고 처리는 반복하지 않는다")
    void expiresReadyOnClosedOrder(PgPaymentRes.Status status) {
        // given
        var other = create.execute(new CreatePaymentCommand(buyer, order, 100)).paymentId();
        var processing = impl.startApproval(new ApprovePaymentCommand(other, buyer, key)).processing();
        impl.applyResult(processing, new PgPaymentRes(key, processing.pgOrderId(), 100, status, status.name()));
        var deadline = jdbc.queryForObject("SELECT expires_at FROM orders WHERE order_id=?", LocalDateTime.class, order);
        doReturn(deadline.atZone(clock.getZone()).toInstant()).when(clock).instant();
        clearInvocations(paidApi, confirmApi, releaseApi);
        // when
        var result = expire.execute(new ExpirePaymentCommand(payment));
        var repeated = expire.execute(new ExpirePaymentCommand(payment));
        // then
        assertThat(result.status().name()).isEqualTo("EXPIRED");
        assertThat(repeated.status()).isEqualTo(result.status());
        assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?", String.class, payment)).isEqualTo("EXPIRED");
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?", String.class, order))
                .isEqualTo(status == PgPaymentRes.Status.SUCCESS ? "PAID" : "CANCELLED");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?", String.class, order))
                .containsOnly(status == PgPaymentRes.Status.SUCCESS ? "CONFIRMED" : "RELEASED");
        verifyNoInteractions(pg, paidApi, confirmApi, releaseApi);
    }

    @Test
    @DisplayName("기한에 신규 승인 시작과 만료가 경합하면 승인은 거부되고 전체 예약은 한 번만 해제된다")
    void newApprovalRacesExpiration() throws Exception {
        // given
        var deadline = jdbc.queryForObject("SELECT expires_at FROM orders WHERE order_id=?", LocalDateTime.class, order);
        doReturn(deadline.atZone(clock.getZone()).toInstant()).when(clock).instant();
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        clearInvocations(releaseApi);
        try {
            // when
            var approval = executor.submit(() -> {
                if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("timeout");
                return approve.execute(new ApprovePaymentCommand(payment, buyer, key));
            });
            var expiration = executor.submit(() -> {
                if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("timeout");
                return expire.execute(new ExpirePaymentCommand(payment));
            });
            start.countDown();
            // then
            var failure = Assertions.assertThrows(ExecutionException.class, () -> approval.get(15, TimeUnit.SECONDS));
            assertThat(failure.getCause()).isInstanceOf(com.ecommerce.project.global.exception.BusinessException.class);
            assertThat(expiration.get(15, TimeUnit.SECONDS).status().name()).isEqualTo("EXPIRED");
            assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?", String.class, order)).isEqualTo("EXPIRED");
            assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?", String.class, order)).containsExactly("RELEASED", "RELEASED");
            verify(releaseApi, times(1)).execute(new com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq(order));
            verifyNoInteractions(pg);
        } finally { start.countDown(); executor.shutdownNow(); }
    }

    @Autowired RetryPaymentUseCase retry;

    @Test
    @DisplayName("종료 이력에서 재시도한 결제는 승인 불명확과 복구를 거쳐 만료되고 원본 이력을 보존한다")
    void retryApprovalRecoveryExpirationLifecycle() {
        // given
        jdbc.update("UPDATE payment SET payment_status='ABORTED' WHERE payment_id=?", payment);
        var original = jdbc.queryForMap("SELECT * FROM payment WHERE payment_id=?", payment);
        // when
        var retried = retry.execute(new RetryPaymentCommand(buyer, payment));
        when(pg.approve(any())).thenThrow(new IllegalStateException("PG timeout"));
        assertThat(approve.execute(new ApprovePaymentCommand(retried.paymentId(), buyer, key)).status().name()).isEqualTo("UNKNOWN");
        when(pg.findByPaymentKey(key)).thenReturn(new PgPaymentRes(key, retried.pgOrderId(), 100, PgPaymentRes.Status.UNKNOWN, "UNKNOWN"));
        assertThat(recover.execute(new RecoverPaymentCommand(retried.paymentId())).status().name()).isEqualTo("UNKNOWN");
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?", String.class, order)).isEqualTo("READY");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?", String.class, order)).containsOnly("RESERVED");
        var deadline = retried.expiresAt();
        doReturn(deadline.atZone(clock.getZone()).toInstant()).when(clock).instant();
        when(pg.findByPaymentKey(key)).thenReturn(new PgPaymentRes(key, retried.pgOrderId(), 100, PgPaymentRes.Status.EXPIRED, "EXPIRED"));
        clearInvocations(releaseApi);
        var result = expire.execute(new ExpirePaymentCommand(retried.paymentId()));
        // then
        assertThat(result.status().name()).isEqualTo("EXPIRED");
        assertThat(recover.execute(new RecoverPaymentCommand(retried.paymentId())).status().name()).isEqualTo("EXPIRED");
        assertThat(expire.execute(new ExpirePaymentCommand(retried.paymentId())).status().name()).isEqualTo("EXPIRED");
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?", String.class, order)).isEqualTo("EXPIRED");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?", String.class, order)).containsExactly("RELEASED", "RELEASED");
        assertThat(jdbc.queryForMap("SELECT * FROM payment WHERE payment_id=?", payment)).isEqualTo(original);
        assertThat(retried.pgOrderId()).isNotEqualTo(original.get("pg_order_id"));
        verify(releaseApi, times(1)).execute(new com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq(order));
        verify(pg, times(2)).approve(any());
    }

    @Test @DisplayName("만료 중 두 번째 예약 해제 실패는 첫 예약과 주문 결제까지 롤백한다")
    void rollback() {
        // given
        var deadline = jdbc.queryForObject("SELECT expires_at FROM orders WHERE order_id=?", LocalDateTime.class, order);
        doReturn(deadline.atZone(clock.getZone()).toInstant()).when(clock).instant();
        long second = jdbc.queryForList("SELECT inventory_reservation_id FROM inventory_reservation WHERE order_id=? ORDER BY inventory_reservation_id",Long.class,order).getLast();
        jdbc.update("UPDATE inventory_reservation SET inventory_reservation_status='CONFIRMED' WHERE inventory_reservation_id=?",second);
        // when & then
        assertThatThrownBy(() -> expire.execute(new ExpirePaymentCommand(payment))).isInstanceOf(RuntimeException.class);
        assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?",String.class,payment)).isEqualTo("READY");
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo("READY");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=? ORDER BY inventory_reservation_id",String.class,order)).containsExactly("RESERVED","CONFIRMED");
    }

    @Test @DisplayName("동일 주문의 UNKNOWN 결제가 있으면 준비 결제와 예약을 유지한다")
    void unresolvedSibling() {
        // given
        var other = create.execute(new CreatePaymentCommand(buyer,order,100)).paymentId();
        impl.startApproval(new ApprovePaymentCommand(other,buyer,key));
        var deadline = jdbc.queryForObject("SELECT expires_at FROM orders WHERE order_id=?", LocalDateTime.class, order);
        doReturn(deadline.atZone(clock.getZone()).toInstant()).when(clock).instant();
        jdbc.update("UPDATE payment SET payment_status='UNKNOWN' WHERE payment_id=?",other);
        // when
        var result = expire.execute(new ExpirePaymentCommand(payment));
        // then
        assertThat(result.status().name()).isEqualTo("READY");
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo("READY");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order)).containsOnly("RESERVED");
        verifyNoInteractions(pg);
    }
    @Test @DisplayName("복구와 복수 만료 실행이 겹쳐도 PG 성공 후속 처리를 한 번만 반영한다")
    void concurrentLifecycle() throws Exception {
        // given
        var p = impl.startApproval(new ApprovePaymentCommand(payment,buyer,key)).processing();
        var deadline = jdbc.queryForObject("SELECT expires_at FROM orders WHERE order_id=?",LocalDateTime.class,order);
        doReturn(deadline.atZone(clock.getZone()).toInstant()).when(clock).instant();
        var entered = new CountDownLatch(3);
        when(pg.findByPaymentKey(key)).thenAnswer(inv -> {
            entered.countDown();
            if (!entered.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("timeout");
            return new PgPaymentRes(key,p.pgOrderId(),100,PgPaymentRes.Status.SUCCESS,"DONE");
        });
        var executor = Executors.newFixedThreadPool(3);
        try {
            // when
            var recovery = executor.submit(() -> recover.execute(new RecoverPaymentCommand(payment)));
            var first = executor.submit(() -> expire.execute(new ExpirePaymentCommand(payment)));
            var second = executor.submit(() -> expire.execute(new ExpirePaymentCommand(payment)));
            assertThat(recovery.get(15,TimeUnit.SECONDS).status().name()).isEqualTo("DONE");
            assertThat(first.get(15,TimeUnit.SECONDS).status().name()).isEqualTo("DONE");
            assertThat(second.get(15,TimeUnit.SECONDS).status().name()).isEqualTo("DONE");
            // then
            verify(paidApi, times(1)).execute(new com.ecommerce.project.order.api.request.MarkOrderPaidReq(order));
            verify(confirmApi, times(1)).execute(new com.ecommerce.project.inventory.api.request.ConfirmInventoryReservationReq(order));
            assertThat(jdbc.queryForList("SELECT total_quantity FROM inventory WHERE variant_id IN (SELECT variant_id FROM order_item WHERE order_id=?)",Integer.class,order)).containsExactly(10, 10);
            assertThat(jdbc.queryForList("SELECT i.total_quantity - (SELECT COALESCE(SUM(r.quantity), 0) FROM inventory_reservation r WHERE r.inventory_id=i.inventory_id AND r.inventory_reservation_status IN ('RESERVED','CONFIRMED')) FROM inventory i WHERE i.variant_id IN (SELECT variant_id FROM order_item WHERE order_id=?)", Integer.class, order)).containsExactly(9, 9);
            assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?", String.class, order)).containsExactly("CONFIRMED", "CONFIRMED");
            verify(pg, never()).approve(any());
        } finally { executor.shutdownNow(); }
    }
    @Test @DisplayName("전체 예약 해제 후 실패하면 모두 복원하고 다음 만료 실행에서 완료한다")
    void rollbackAllReservationsAndRetry() {
        // given
        var deadline = jdbc.queryForObject("SELECT expires_at FROM orders WHERE order_id=?",LocalDateTime.class,order);
        doReturn(deadline.atZone(clock.getZone()).toInstant()).when(clock).instant();
        var request = new com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq(order);
        doAnswer(inv -> { inv.callRealMethod(); throw new IllegalStateException("after release"); })
                .when(releaseApi).execute(request);
        // when & then
        assertThatThrownBy(() -> expire.execute(new ExpirePaymentCommand(payment))).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?",String.class,payment)).isEqualTo("READY");
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo("READY");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order)).containsExactly("RESERVED","RESERVED");
        doCallRealMethod().when(releaseApi).execute(request);
        assertThat(expire.execute(new ExpirePaymentCommand(payment)).status().name()).isEqualTo("EXPIRED");
        assertThat(expire.execute(new ExpirePaymentCommand(payment)).status().name()).isEqualTo("EXPIRED");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order)).containsExactly("RELEASED","RELEASED");
        verifyNoInteractions(pg);
    }

    @Test @DisplayName("PG 성공의 로컬 반영 실패는 다음 실행에서 조회 결과만 재반영한다")
    void successfulPgRetry() {
        // given
        var p = impl.startApproval(new ApprovePaymentCommand(payment,buyer,key)).processing();
        var deadline = jdbc.queryForObject("SELECT expires_at FROM orders WHERE order_id=?",LocalDateTime.class,order);
        doReturn(deadline.atZone(clock.getZone()).toInstant()).when(clock).instant();
        when(pg.findByPaymentKey(key)).thenReturn(new PgPaymentRes(key,p.pgOrderId(),100,PgPaymentRes.Status.SUCCESS,"DONE"));
        doAnswer(inv -> { inv.callRealMethod(); throw new IllegalStateException("after confirm"); }).when(confirmApi).execute(new com.ecommerce.project.inventory.api.request.ConfirmInventoryReservationReq(order));
        // when & then
        assertThatThrownBy(() -> expire.execute(new ExpirePaymentCommand(payment))).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?",String.class,payment)).isEqualTo("IN_PROGRESS");
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo("READY");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order)).containsOnly("RESERVED");
        doCallRealMethod().when(confirmApi).execute(new com.ecommerce.project.inventory.api.request.ConfirmInventoryReservationReq(order));
        assertThat(expire.execute(new ExpirePaymentCommand(payment)).status().name()).isEqualTo("DONE");
        verify(pg, never()).approve(any());
    }
}
