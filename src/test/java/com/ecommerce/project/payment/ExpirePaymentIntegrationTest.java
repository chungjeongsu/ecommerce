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
        jdbc.update("INSERT INTO orders(order_code,buyer_id,order_status,created_at,expires_at) VALUES (UNHEX(REPLACE(?,'-','')),?,'ACCEPTED',?,?)", code,buyer,now,now.plusHours(1));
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
    @Autowired com.ecommerce.project.order.internal.application.usecase.ExpireOrderUseCase expireOrder;
    void expireOrderNow() {
        expireOrder.execute(new com.ecommerce.project.order.internal.application.command.ExpireOrderCommand(order, LocalDateTime.now(clock)));
    }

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
            .isEqualTo(switch(status) { case SUCCESS -> "ACCEPTED"; case FINAL_FAILURE -> "CANCELLED"; case EXPIRED -> "EXPIRED"; default -> "ACCEPTED"; });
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
        clearInvocations(confirmApi, releaseApi);
        // when
        var result = expire.execute(new ExpirePaymentCommand(payment));
        var repeated = expire.execute(new ExpirePaymentCommand(payment));
        // then
        assertThat(result.status().name()).isEqualTo("EXPIRED");
        assertThat(repeated.status()).isEqualTo(result.status());
        assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?", String.class, payment)).isEqualTo("EXPIRED");
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?", String.class, order))
                .isEqualTo(status == PgPaymentRes.Status.SUCCESS ? "ACCEPTED" : "CANCELLED");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?", String.class, order))
                .containsOnly(status == PgPaymentRes.Status.SUCCESS ? "CONFIRMED" : "RELEASED");
        verifyNoInteractions(pg, confirmApi, releaseApi);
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
                expireOrderNow();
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
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?", String.class, order)).isEqualTo("ACCEPTED");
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
        assertThatThrownBy(() -> expireOrderNow()).isInstanceOf(RuntimeException.class);
        assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?",String.class,payment)).isEqualTo("READY");
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo("ACCEPTED");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=? ORDER BY inventory_reservation_id",String.class,order)).containsExactly("RESERVED","CONFIRMED");
    }

    @Test @DisplayName("UNKNOWN 이력과 무관하게 준비 결제만 만료하고 예약을 유지한다")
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
        assertThat(result.status().name()).isEqualTo("EXPIRED");
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo("ACCEPTED");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order)).containsOnly("RESERVED");
        verifyNoInteractions(pg);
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
        assertThatThrownBy(() -> expireOrderNow()).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?",String.class,payment)).isEqualTo("READY");
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo("ACCEPTED");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order)).containsExactly("RESERVED","RESERVED");
        doCallRealMethod().when(releaseApi).execute(request);
        expireOrderNow();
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
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo("ACCEPTED");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order)).containsOnly("RESERVED");
        doCallRealMethod().when(confirmApi).execute(new com.ecommerce.project.inventory.api.request.ConfirmInventoryReservationReq(order));
        assertThat(expire.execute(new ExpirePaymentCommand(payment)).status().name()).isEqualTo("DONE");
        verify(pg, never()).approve(any());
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
            verify(confirmApi, times(1)).execute(new com.ecommerce.project.inventory.api.request.ConfirmInventoryReservationReq(order));
            assertThat(jdbc.queryForList("SELECT total_quantity FROM inventory WHERE variant_id IN (SELECT variant_id FROM order_item WHERE order_id=?)",Integer.class,order)).containsExactly(10, 10);
            assertThat(jdbc.queryForList("SELECT i.total_quantity - (SELECT COALESCE(SUM(r.quantity), 0) FROM inventory_reservation r WHERE r.inventory_id=i.inventory_id AND r.inventory_reservation_status IN ('RESERVED','CONFIRMED')) FROM inventory i WHERE i.variant_id IN (SELECT variant_id FROM order_item WHERE order_id=?)", Integer.class, order)).containsExactly(9, 9);
            assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?", String.class, order)).containsExactly("CONFIRMED", "CONFIRMED");
            verify(pg, never()).approve(any());
        } finally { executor.shutdownNow(); }
    }
    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"-60,true", "60,false", "60,true", "-60,false", "0,true", "0,false"})
    @DisplayName("독립 기한과 실행 순서에 따라 중간 상태를 보존하고 같은 최종 상태에 도달한다")
    void independentDeadlines(int difference, boolean orderFirst) {
        // given
        var orderDeadline = jdbc.queryForObject("SELECT expires_at FROM orders WHERE order_id=?", LocalDateTime.class, order);
        var paymentDeadline = orderDeadline.plusSeconds(difference);
        jdbc.update("UPDATE payment SET expires_at=? WHERE payment_id=?", paymentDeadline, payment);
        var first = orderFirst ? orderDeadline : paymentDeadline;
        doReturn(first.atZone(clock.getZone()).toInstant()).when(clock).instant();
        // when
        if (orderFirst) expireOrderNow();
        else expire.execute(new ExpirePaymentCommand(payment));
        // then
        assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?", String.class, payment))
                .isEqualTo(orderFirst ? "READY" : "EXPIRED");
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?", String.class, order))
                .isEqualTo(orderFirst ? "EXPIRED" : "ACCEPTED");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?", String.class, order))
                .containsOnly(orderFirst ? "RELEASED" : "RESERVED");
        var last = orderDeadline.isAfter(paymentDeadline) ? orderDeadline : paymentDeadline;
        doReturn(last.atZone(clock.getZone()).toInstant()).when(clock).instant();
        expireOrderNow();
        expire.execute(new ExpirePaymentCommand(payment));
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?", String.class, order)).isEqualTo("EXPIRED");
        assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?", String.class, payment)).isEqualTo("EXPIRED");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?", String.class, order)).containsOnly("RELEASED");
        verifyNoInteractions(pg);
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"IN_PROGRESS", "UNKNOWN"})
    @DisplayName("PG 확정 만료가 주문 기한보다 빠르면 예약을 유지하고 주문 기한에 종료한다")
    void pgExpirationBeforeOrderDeadline(String status) {
        // given
        var processing = impl.startApproval(new ApprovePaymentCommand(payment,buyer,key)).processing();
        var paymentDeadline = LocalDateTime.now().withNano(0).plusMinutes(1);
        jdbc.update("UPDATE payment SET payment_status=?, expires_at=? WHERE payment_id=?", status, paymentDeadline, payment);
        doReturn(paymentDeadline.atZone(clock.getZone()).toInstant()).when(clock).instant();
        when(pg.findByPaymentKey(key)).thenAnswer(inv -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            return new PgPaymentRes(key,processing.pgOrderId(),100,PgPaymentRes.Status.EXPIRED,"EXPIRED");
        });
        // when
        assertThat(expire.execute(new ExpirePaymentCommand(payment)).status().name()).isEqualTo("EXPIRED");
        // then
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo("ACCEPTED");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order)).containsOnly("RESERVED");
        var deadline = jdbc.queryForObject("SELECT expires_at FROM orders WHERE order_id=?",LocalDateTime.class,order);
        doReturn(deadline.atZone(clock.getZone()).toInstant()).when(clock).instant();
        expireOrderNow();
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order)).containsOnly("RELEASED");
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans={false,true})
    @DisplayName("주문 만료가 잠금을 보유하면 READY 만료와 승인 시작은 MySQL에서 대기 후 최신 주문을 확인한다")
    void orderExpirationSerializesPayment(boolean approval) throws Exception {
        // given
        var deadline = jdbc.queryForObject("SELECT expires_at FROM orders WHERE order_id=?",LocalDateTime.class,order);
        doReturn(deadline.atZone(clock.getZone()).toInstant()).when(clock).instant();
        var locked = new CountDownLatch(1);
        var proceed = new CountDownLatch(1);
        doAnswer(inv -> {
            locked.countDown();
            if (!proceed.await(15,TimeUnit.SECONDS)) throw new IllegalStateException("timeout");
            return inv.callRealMethod();
        }).when(releaseApi).execute(new com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq(order));
        var executor = Executors.newFixedThreadPool(2);
        try {
            // when
            var first = executor.submit(() -> expireOrderNow());
            assertThat(locked.await(15,TimeUnit.SECONDS)).isTrue();
            var second = executor.submit(() -> {
                if (approval) return approve.execute(new ApprovePaymentCommand(payment,buyer,key)).status();
                return expire.execute(new ExpirePaymentCommand(payment)).status();
            });
            long until = System.nanoTime()+TimeUnit.SECONDS.toNanos(15);
            boolean waiting = false;
            while (!waiting && System.nanoTime()<until) {
                waiting = jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.processlist WHERE id<>connection_id() AND lower(info) LIKE '%for update%'",Integer.class)>0;
                Thread.yield();
            }
            // then
            assertThat(waiting).isTrue();
            proceed.countDown();
            first.get(15,TimeUnit.SECONDS);
            if (approval) assertThatThrownBy(() -> second.get(15,TimeUnit.SECONDS)).hasCauseInstanceOf(com.ecommerce.project.global.exception.BusinessException.class);
            else assertThat(second.get(15,TimeUnit.SECONDS).name()).isEqualTo("EXPIRED");
            assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo("EXPIRED");
            assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?",String.class,payment)).isEqualTo(approval?"READY":"EXPIRED");
            assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order)).containsOnly("RELEASED");
            verifyNoInteractions(pg);
        } finally { proceed.countDown(); executor.shutdownNow(); assertThat(executor.awaitTermination(15,TimeUnit.SECONDS)).isTrue(); }
    }

    @Autowired com.ecommerce.project.product.internal.application.usecase.DeleteProductUseCase deleteProduct;
    @Autowired com.ecommerce.project.product.internal.application.usecase.RestoreProductUseCase restoreProduct;
    @Autowired com.ecommerce.project.inventory.internal.application.usecase.ResumeInventoryUseCase resumeInventory;
    @Autowired com.ecommerce.project.order.internal.application.usecase.CreateOrderUseCase createOrder;

    @Test
    @DisplayName("상품 삭제 뒤 기존 결제 완료와 재고 마감을 보존하고 복구와 별도 판매 재개 후 재주문한다")
    void deletionPaymentRestorationLifecycle() {
        // given
        String email = UUID.randomUUID()+"@seller.test";
        jdbc.update("INSERT INTO users(name,email,password_hash,user_role,user_status) VALUES ('seller',?,?,'SELLER','ACTIVE')",email,"$2a$10$"+"a".repeat(53));
        long seller = jdbc.queryForObject("SELECT user_id FROM users WHERE email=?",Long.class,email);
        String name = "p"+order;
        jdbc.update("INSERT INTO product(seller_id,name,product_status) VALUES (?,?,'ACTIVE')",seller,name);
        long product = jdbc.queryForObject("SELECT product_id FROM product WHERE name=?",Long.class,name);
        var variants = jdbc.queryForList("SELECT variant_id FROM order_item WHERE order_id=? ORDER BY variant_id",Long.class,order);
        for (long variant:variants) jdbc.update("INSERT INTO variant(variant_id,product_id,price,variant_status) VALUES (?,?,50,'ACTIVE')",variant,product);
        var processing = impl.startApproval(new ApprovePaymentCommand(payment,buyer,key)).processing();
        // when
        deleteProduct.execute(new com.ecommerce.project.product.internal.application.command.DeleteProductCommand(seller,product));
        assertThat(jdbc.queryForList("SELECT inventory_status FROM inventory WHERE variant_id IN (?,?)",String.class,variants.getFirst(),variants.getLast())).containsOnly("CLOSING");
        impl.applyResult(processing,new PgPaymentRes(key,processing.pgOrderId(),100,PgPaymentRes.Status.SUCCESS,"DONE"));
        // then
        assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?",String.class,payment)).isEqualTo("DONE");
        assertThat(jdbc.queryForList("SELECT inventory_status FROM inventory WHERE variant_id IN (?,?)",String.class,variants.getFirst(),variants.getLast())).containsOnly("CLOSED");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order)).containsOnly("CONFIRMED");
        restoreProduct.execute(new com.ecommerce.project.product.internal.application.command.RestoreProductCommand(seller,product));
        assertThat(jdbc.queryForList("SELECT inventory_status FROM inventory WHERE variant_id IN (?,?)",String.class,variants.getFirst(),variants.getLast())).containsOnly("CLOSED");
        var command = new com.ecommerce.project.order.internal.application.command.CreateOrderCommand(buyer,variants.stream().map(v -> new com.ecommerce.project.order.internal.application.command.CreateOrderCommand.Item(v,1,50L)).toList());
        assertThatThrownBy(() -> createOrder.execute(command)).isInstanceOf(RuntimeException.class);
        for (long variant:variants) resumeInventory.execute(new com.ecommerce.project.inventory.internal.application.command.ResumeInventoryCommand(seller,variant));
        assertThat(createOrder.execute(command)).isInstanceOf(com.ecommerce.project.order.internal.application.result.CreateOrderSuccessResult.class);
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo("ACCEPTED");
        assertThat(jdbc.queryForList("SELECT product_name FROM order_item WHERE order_id=?",String.class,order)).containsOnly("product");
    }

    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.ecommerce.project.inventory.api.GetOrderReservationStatusApi reservationStatus;

    @Test
    @DisplayName("승인 시작이 먼저 잠그면 주문 만료는 MySQL에서 대기 후 진행 중 이력을 보고 예약을 유지한다")
    void approvalSerializesOrderExpiration() throws Exception {
        // given
        var deadline = jdbc.queryForObject("SELECT expires_at FROM orders WHERE order_id=?",LocalDateTime.class,order);
        var locked = new CountDownLatch(1);
        var proceed = new CountDownLatch(1);
        var target = (com.ecommerce.project.inventory.api.GetOrderReservationStatusApi)
                org.springframework.test.util.AopTestUtils.getUltimateTargetObject(reservationStatus);
        doAnswer(inv -> {
            locked.countDown();
            if (!proceed.await(15,TimeUnit.SECONDS)) throw new IllegalStateException("timeout");
            return inv.callRealMethod();
        }).when(target).execute(any());
        var executor = Executors.newFixedThreadPool(2);
        try {
            // when
            var first = executor.submit(() -> impl.startApproval(new ApprovePaymentCommand(payment,buyer,key)));
            assertThat(locked.await(15,TimeUnit.SECONDS)).isTrue();
            var second = executor.submit(() -> expireOrder.execute(new com.ecommerce.project.order.internal.application.command.ExpireOrderCommand(order,deadline)));
            long until = System.nanoTime()+TimeUnit.SECONDS.toNanos(15);
            boolean waiting=false;
            while (!waiting && System.nanoTime()<until) {
                waiting=jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.processlist WHERE id<>connection_id() AND lower(info) LIKE '%for update%'",Integer.class)>0;
                Thread.yield();
            }
            // then
            assertThat(waiting).isTrue();
            proceed.countDown();
            assertThat(first.get(15,TimeUnit.SECONDS).processing()).isNotNull();
            assertThat(second.get(15,TimeUnit.SECONDS).skipped()).isTrue();
            assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?",String.class,payment)).isEqualTo("IN_PROGRESS");
            assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo("ACCEPTED");
            assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order)).containsOnly("RESERVED");
        } finally { proceed.countDown(); executor.shutdownNow(); assertThat(executor.awaitTermination(15,TimeUnit.SECONDS)).isTrue(); reset(target); }
    }

}
