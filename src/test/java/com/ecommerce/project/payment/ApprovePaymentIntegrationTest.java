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
@org.springframework.test.context.TestPropertySource(properties = {
        "spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.connection-timeout=3000"
})
@org.springframework.test.context.TestPropertySource(properties = "spring.jpa.show-sql=true")
class ApprovePaymentIntegrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired ApprovePaymentUseCase approve;
    @Autowired ApprovePaymentUseCaseImpl impl;
    @Autowired CreatePaymentUseCase create;
    @Autowired PgClient pg;
    @Autowired PlatformTransactionManager manager;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.ecommerce.project.inventory.api.ConfirmInventoryReservationApi confirmApi;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.ecommerce.project.inventory.api.ReleaseInventoryReservationApi releaseApi;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    Clock clock;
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
    @ParameterizedTest @EnumSource(value=PgPaymentRes.Status.class, names={"SUCCESS","FINAL_FAILURE","UNKNOWN","IN_PROGRESS"})
    @DisplayName("실제 MySQL에서 PG 결과별 결제 주문 전체 예약 상태를 저장한다")
    void states(PgPaymentRes.Status status) {
        // given
        when(pg.approve(any())).thenAnswer(inv -> {
            var req = (com.ecommerce.project.payment.internal.infra.request.PgApprovalReq) inv.getArgument(0);
            return new PgPaymentRes(req.pgPaymentKey(),req.pgOrderId(),req.amount(),status,status.name());
        });
        // when
        approve.execute(new ApprovePaymentCommand(payment,buyer,key));
        // then
        String expected = switch(status) {case SUCCESS -> "DONE"; case FINAL_FAILURE -> "ABORTED"; case EXPIRED -> "EXPIRED"; case UNKNOWN -> "UNKNOWN"; case IN_PROGRESS -> "IN_PROGRESS";};
        assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?",String.class,payment)).isEqualTo(expected);
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo(status==PgPaymentRes.Status.SUCCESS?"ACCEPTED": status==PgPaymentRes.Status.FINAL_FAILURE?"CANCELLED":"ACCEPTED");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order)).containsExactly(status==PgPaymentRes.Status.SUCCESS?"CONFIRMED":status==PgPaymentRes.Status.FINAL_FAILURE || status==PgPaymentRes.Status.EXPIRED?"RELEASED":"RESERVED",status==PgPaymentRes.Status.SUCCESS?"CONFIRMED":status==PgPaymentRes.Status.FINAL_FAILURE || status==PgPaymentRes.Status.EXPIRED?"RELEASED":"RESERVED");
    }
    @ParameterizedTest
    @EnumSource(value=com.ecommerce.project.payment.internal.domain.PaymentStatus.class, names={"IN_PROGRESS","UNKNOWN"})
    @DisplayName("기한 도달 PG 만료는 결제 주문을 만료하고 전체 예약을 해제하며 중복 결과를 보존한다")
    void expiredAtDeadline(com.ecommerce.project.payment.internal.domain.PaymentStatus state) {
        // given
        var p = impl.startApproval(new ApprovePaymentCommand(payment,buyer,key)).processing();
        if (state == com.ecommerce.project.payment.internal.domain.PaymentStatus.UNKNOWN) impl.markUnknown(p);
        var deadline = jdbc.queryForObject("SELECT expires_at FROM orders WHERE order_id=?", LocalDateTime.class, order);
        doReturn(deadline.atZone(clock.getZone()).toInstant()).when(clock).instant();
        var response = new PgPaymentRes(key,p.pgOrderId(),100,PgPaymentRes.Status.EXPIRED,"EXPIRED");
        // when
        assertThat(impl.applyResult(p,response).status().name()).isEqualTo("EXPIRED");
        impl.applyResult(p,response);
        // then
        assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?",String.class,payment)).isEqualTo("EXPIRED");
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo("EXPIRED");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order)).containsExactly("RELEASED","RELEASED");
        assertThat(jdbc.queryForList("SELECT total_quantity FROM inventory WHERE variant_id IN (SELECT variant_id FROM order_item WHERE order_id=?)",Integer.class,order)).containsOnly(10);
    }

    @Test @DisplayName("기한 전 PG 확정 만료는 결제만 만료하고 주문 전체 예약과 키를 보존한다")
    void prematurePgExpiry() {
        // given
        when(pg.approve(any())).thenAnswer(inv -> {
            var req = (com.ecommerce.project.payment.internal.infra.request.PgApprovalReq) inv.getArgument(0);
            return new PgPaymentRes(req.pgPaymentKey(),req.pgOrderId(),100,PgPaymentRes.Status.EXPIRED,"EXPIRED");
        });
        // when & then
        assertThat(approve.execute(new ApprovePaymentCommand(payment,buyer,key)).status().name()).isEqualTo("EXPIRED");
        assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?",String.class,payment)).isEqualTo("EXPIRED");
        assertThat(jdbc.queryForObject("SELECT pg_payment_key FROM payment WHERE payment_id=?",String.class,payment)).isEqualTo(key);
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo("ACCEPTED");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order)).containsExactly("RESERVED","RESERVED");
    }
    @Test @DisplayName("PG 호출 직전에 커밋이 보이고 PG 동안 트랜잭션과 주문 결제 잠금이 없다")
    void boundary() {
        // given
        when(pg.approve(any())).thenAnswer(inv -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            var executor = Executors.newSingleThreadExecutor();
            try {
                executor.submit(() -> new TransactionTemplate(manager).executeWithoutResult(s -> {
                    assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=? FOR UPDATE",String.class,payment)).isEqualTo("IN_PROGRESS");
                    assertThat(jdbc.queryForObject("SELECT pg_payment_key FROM payment WHERE payment_id=?",String.class,payment)).isEqualTo(key);
                    jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=? FOR UPDATE",String.class,order);
                })).get(5,TimeUnit.SECONDS);
            } finally { executor.shutdown(); }
            var req = (com.ecommerce.project.payment.internal.infra.request.PgApprovalReq) inv.getArgument(0);
            return new PgPaymentRes(req.pgPaymentKey(),req.pgOrderId(),req.amount(),PgPaymentRes.Status.SUCCESS,"DONE");
        });
        // when
        var result=approve.execute(new ApprovePaymentCommand(payment,buyer,key));
        // then
        assertThat(result.status().name()).isEqualTo("DONE");
    }
    @ParameterizedTest @EnumSource(value=PgPaymentRes.Status.class,names={"SUCCESS","FINAL_FAILURE","EXPIRED"})
    @DisplayName("두 번째 예약 처리 실패는 결제 주문 첫 예약 변경까지 롤백한다")
    void rollback(PgPaymentRes.Status status) {
        // given
        var start=impl.startApproval(new ApprovePaymentCommand(payment,buyer,key));
        jdbc.update("UPDATE inventory_reservation SET inventory_reservation_status='CONFIRMED' WHERE order_id=? ORDER BY inventory_id DESC LIMIT 1",order);
        var p=start.processing();
        if (status == PgPaymentRes.Status.EXPIRED) {
            var deadline = jdbc.queryForObject("SELECT expires_at FROM orders WHERE order_id=?", LocalDateTime.class, order);
            doReturn(deadline.atZone(clock.getZone()).toInstant()).when(clock).instant();
        }
        // when & then
        assertThatThrownBy(() -> impl.applyResult(p,new PgPaymentRes(key,p.pgOrderId(),100,status,status.name()))).isInstanceOf(RuntimeException.class);
        assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?",String.class,payment)).isEqualTo("IN_PROGRESS");
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo("ACCEPTED");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=? ORDER BY inventory_id",String.class,order)).containsExactly("RESERVED","CONFIRMED");
        assertThat(jdbc.queryForList("SELECT total_quantity FROM inventory WHERE variant_id IN (SELECT variant_id FROM order_item WHERE order_id=?)",Integer.class,order)).containsOnly(10);
    }
    @Test @DisplayName("PG 시간 초과는 주문 예약과 모든 승인 식별자를 보존한다")
    void unknown() {
        // given
        when(pg.approve(any())).thenThrow(new IllegalStateException("timeout"));
        // when
        var result=approve.execute(new ApprovePaymentCommand(payment,buyer,key));
        // then
        assertThat(result.status().name()).isEqualTo("UNKNOWN");
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo("ACCEPTED");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order)).containsOnly("RESERVED");
        assertThat(jdbc.queryForObject("SELECT pg_payment_key FROM payment WHERE payment_id=?",String.class,payment)).isEqualTo(key);
    }
    @Test @DisplayName("같은 결제와 같은 주문 다른 결제 경쟁은 PG 승인을 중복 호출하지 않는다")
    void competingApprovals() throws Exception {
        // given
        Long second=create.execute(new CreatePaymentCommand(buyer,order,100)).paymentId();
        var entered=new CountDownLatch(1); var finish=new CountDownLatch(1);
        when(pg.approve(any())).thenAnswer(inv -> {
            entered.countDown(); assertThat(finish.await(10,TimeUnit.SECONDS)).isTrue();
            var req=(com.ecommerce.project.payment.internal.infra.request.PgApprovalReq) inv.getArgument(0);
            return new PgPaymentRes(req.pgPaymentKey(),req.pgOrderId(),100,PgPaymentRes.Status.SUCCESS,"DONE");
        });
        var executor=Executors.newFixedThreadPool(2);
        try {
            var first=executor.submit(() -> approve.execute(new ApprovePaymentCommand(payment,buyer,key)));
            assertThat(entered.await(10,TimeUnit.SECONDS)).isTrue();
            // when & then
            assertThat(executor.submit(() -> approve.execute(new ApprovePaymentCommand(payment,buyer,key))).get(5,TimeUnit.SECONDS).status().name()).isEqualTo("IN_PROGRESS");
            assertThatThrownBy(() -> executor.submit(() -> approve.execute(new ApprovePaymentCommand(second,buyer,key+"other"))).get(5,TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class);
            finish.countDown(); assertThat(first.get(10,TimeUnit.SECONDS).status().name()).isEqualTo("DONE");
            verify(pg,times(1)).approve(any());
        } finally { finish.countDown(); executor.shutdown(); }
    }
    @Test @DisplayName("동일 PG 결과의 동시 반영은 재고 예약을 한 번만 확정하고 총량을 보존한다")
    void duplicateResults() throws Exception {
        // given
        var p=impl.startApproval(new ApprovePaymentCommand(payment,buyer,key)).processing();
        var response=new PgPaymentRes(key,p.pgOrderId(),100,PgPaymentRes.Status.SUCCESS,"DONE");
        var executor=Executors.newFixedThreadPool(2); var start=new CountDownLatch(1);
        try {
            var first=executor.submit(() -> { start.await(); return impl.applyResult(p,response); });
            var second=executor.submit(() -> { start.await(); return impl.applyResult(p,response); });
            // when
            start.countDown();
            // then
            assertThat(first.get(10,TimeUnit.SECONDS).status().name()).isEqualTo("DONE");
            assertThat(second.get(10,TimeUnit.SECONDS).status().name()).isEqualTo("DONE");
            assertThat(jdbc.queryForList("SELECT total_quantity FROM inventory WHERE variant_id IN (SELECT variant_id FROM order_item WHERE order_id=?)",Integer.class,order)).containsExactly(10, 10);
            assertThat(jdbc.queryForList("SELECT i.total_quantity - (SELECT COALESCE(SUM(r.quantity), 0) FROM inventory_reservation r WHERE r.inventory_id=i.inventory_id AND r.inventory_reservation_status IN ('RESERVED','CONFIRMED')) FROM inventory i WHERE i.variant_id IN (SELECT variant_id FROM order_item WHERE order_id=?)", Integer.class, order)).containsExactly(9, 9);
            assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?", String.class, order)).containsExactly("CONFIRMED", "CONFIRMED");
        } finally { executor.shutdown(); }
    }
    @Autowired com.ecommerce.project.payment.internal.persist.PaymentRepository repository;
    @Test @DisplayName("저장소의 같은 결제 잠금은 선행 커밋까지 동시 변경을 대기시킨다")
    void repositoryLock() throws Exception {
        // given
        var locked=new CountDownLatch(1); var finish=new CountDownLatch(1); var attempting=new CountDownLatch(1);
        var executor=Executors.newFixedThreadPool(2);
        try {
            var first=executor.submit(() -> new TransactionTemplate(manager).executeWithoutResult(s -> {
                repository.findByOrderIdOrderByIdAsc(order).getFirst().startApproval(key);
                repository.flush();
                locked.countDown();
                try { if (!finish.await(10,TimeUnit.SECONDS)) throw new IllegalStateException("timeout"); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
            }));
            assertThat(locked.await(10,TimeUnit.SECONDS)).isTrue();
            // when
            var second=executor.submit(() -> new TransactionTemplate(manager).execute(s -> {
                attempting.countDown();
                return repository.findByOrderIdOrderByIdAsc(order).getFirst().getStatus().name();
            }));
            assertThat(attempting.await(5,TimeUnit.SECONDS)).isTrue();
            // then
            assertThatThrownBy(() -> second.get(300,TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
            finish.countDown(); first.get(10,TimeUnit.SECONDS);
            assertThat(second.get(10,TimeUnit.SECONDS)).isEqualTo("IN_PROGRESS");
        } finally { finish.countDown(); executor.shutdown(); }
    }

    @Test @DisplayName("PG 금액 불일치는 전체 상태를 보존하고 실패 로그를 남긴다")
    void mismatchLog() {
        // given
        when(pg.approve(any())).thenAnswer(inv -> {
            var req=(com.ecommerce.project.payment.internal.infra.request.PgApprovalReq) inv.getArgument(0);
            return new PgPaymentRes(req.pgPaymentKey(),req.pgOrderId(),99,PgPaymentRes.Status.SUCCESS,"DONE");
        });
        var logger=(ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(ApprovePaymentUseCaseFacade.class);
        var appender=new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        appender.start(); logger.addAppender(appender);
        try {
            // when & then
            assertThatThrownBy(() -> approve.execute(new ApprovePaymentCommand(payment,buyer,key))).isInstanceOf(RuntimeException.class);
            assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?",String.class,payment)).isEqualTo("IN_PROGRESS");
            assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo("ACCEPTED");
            assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order)).containsOnly("RESERVED");
            assertThat(appender.list.getLast().getFormattedMessage()).contains("paymentId="+payment,"orderId="+order,"pgStatus=SUCCESS");
        } finally { logger.detachAppender(appender); appender.stop(); }
    }

    @ParameterizedTest @EnumSource(value=PgPaymentRes.Status.class,names={"SUCCESS","FINAL_FAILURE","EXPIRED"})
    @DisplayName("재고 API 변경 후 실패해도 모든 예약은 RESERVED로 복원된다")
    void rollbackAllReservations(PgPaymentRes.Status status) {
        // given
        when(pg.approve(any())).thenAnswer(inv -> {
            var req=(com.ecommerce.project.payment.internal.infra.request.PgApprovalReq) inv.getArgument(0);
            if (status == PgPaymentRes.Status.EXPIRED) {
                var deadline = jdbc.queryForObject("SELECT expires_at FROM orders WHERE order_id=?", LocalDateTime.class, order);
                doReturn(deadline.atZone(clock.getZone()).toInstant()).when(clock).instant();
            }
            return new PgPaymentRes(req.pgPaymentKey(),req.pgOrderId(),100,status,status.name());
        });
        if(status==PgPaymentRes.Status.SUCCESS) {
            doAnswer(inv -> { inv.callRealMethod(); throw new IllegalStateException("after confirm"); }).when(confirmApi).execute(new com.ecommerce.project.inventory.api.request.ConfirmInventoryReservationReq(order));
        } else {
            doAnswer(inv -> { inv.callRealMethod(); throw new IllegalStateException("after release"); }).when(releaseApi).execute(new com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq(order));
        }
        // when & then
        assertThatThrownBy(() -> approve.execute(new ApprovePaymentCommand(payment,buyer,key))).isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?",String.class,payment)).isEqualTo("IN_PROGRESS");
        assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?",String.class,order)).isEqualTo("ACCEPTED");
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?",String.class,order)).containsExactly("RESERVED","RESERVED");
        assertThat(jdbc.queryForList("SELECT total_quantity FROM inventory WHERE variant_id IN (SELECT variant_id FROM order_item WHERE order_id=?)",Integer.class,order)).containsOnly(10);
    }


    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"MISSING", "CONFIRMED", "RELEASED", "QUANTITY"})
    @DisplayName("실제 예약 오류는 승인 상태와 키를 롤백하고 PG를 호출하지 않는다")
    void rejectsInvalidReservationBeforePg(String fault) {
        // given
        if (fault.equals("MISSING")) jdbc.update("DELETE FROM inventory_reservation WHERE order_id=? LIMIT 1", order);
        else if (fault.equals("QUANTITY")) jdbc.update("UPDATE inventory_reservation SET quantity=2 WHERE order_id=? LIMIT 1", order);
        else jdbc.update("UPDATE inventory_reservation SET inventory_reservation_status=? WHERE order_id=? LIMIT 1", fault, order);
        var before = jdbc.queryForMap("SELECT * FROM payment WHERE payment_id=?", payment);
        clearInvocations(pg);
        // when & then
        assertThatThrownBy(() -> approve.execute(new ApprovePaymentCommand(payment,buyer,key))).isInstanceOf(com.ecommerce.project.global.exception.BusinessException.class);
        assertThat(jdbc.queryForMap("SELECT * FROM payment WHERE payment_id=?", payment)).isEqualTo(before);
        verifyNoInteractions(pg);
    }
    @Autowired com.ecommerce.project.order.internal.application.usecase.CancelOrderUseCase cancelOrder;
    @Autowired javax.sql.DataSource dataSource;

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
    @DisplayName("승인 시작과 주문 취소는 주문 잠금에서 대기하고 먼저 커밋된 결과만 유지한다")
    void approvalAndCancellationSerialize(boolean approvalFirst) throws Exception {
        // given
        var code = UUID.fromString(jdbc.queryForObject("SELECT BIN_TO_UUID(order_code) FROM orders WHERE order_id=?", String.class, order));
        var held = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var connectionId = new CompletableFuture<Long>();
        var processing = new java.util.concurrent.atomic.AtomicReference<PaymentProcessingResult>();
        Runnable approval = () -> processing.set(impl.startApproval(new ApprovePaymentCommand(payment, buyer, key)).processing());
        Runnable cancellation = () -> cancelOrder.execute(new com.ecommerce.project.order.internal.application.command.CancelOrderCommand(buyer, code));
        var tx = new TransactionTemplate(manager);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> tx.executeWithoutResult(s -> {
                (approvalFirst ? approval : cancellation).run();
                held.countDown();
                try { assertThat(release.await(20, TimeUnit.SECONDS)).isTrue(); }
                catch (InterruptedException ex) { throw new AssertionError(ex); }
            }));
            assertThat(held.await(10, TimeUnit.SECONDS)).isTrue();
            // when
            var second = executor.submit(() -> tx.executeWithoutResult(s -> {
                connectionId.complete(jdbc.queryForObject("SELECT CONNECTION_ID()", Long.class));
                (approvalFirst ? cancellation : approval).run();
            }));
            try {
                long id = connectionId.get(10, TimeUnit.SECONDS);
                String url;
                url = dataSource.unwrap(com.zaxxer.hikari.HikariDataSource.class).getJdbcUrl();
                try (var observer = java.sql.DriverManager.getConnection(url, "root", "test");
                     var statement = observer.prepareStatement("SELECT COUNT(*) FROM performance_schema.data_lock_waits w JOIN performance_schema.threads t ON t.THREAD_ID=w.REQUESTING_THREAD_ID JOIN performance_schema.data_locks l ON l.ENGINE_LOCK_ID=w.REQUESTING_ENGINE_LOCK_ID WHERE l.OBJECT_NAME='orders' AND t.PROCESSLIST_ID=?")) {
                    statement.setLong(1, id);
                    boolean waiting = false;
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                    while (System.nanoTime() < deadline && !second.isDone()) {
                        try (var rows = statement.executeQuery()) { rows.next(); if (rows.getLong(1) > 0) { waiting = true; break; } }
                    }
                    assertThat(waiting).isTrue();
                }
            } finally { release.countDown(); }
            first.get(10, TimeUnit.SECONDS);
            // then
            assertThatThrownBy(() -> second.get(10, TimeUnit.SECONDS)).hasCauseInstanceOf(com.ecommerce.project.global.exception.BusinessException.class);
            if (approvalFirst) {
                var p = processing.get();
                impl.applyResult(p, new PgPaymentRes(key, p.pgOrderId(), 100, PgPaymentRes.Status.SUCCESS, "DONE"));
            }
            assertThat(jdbc.queryForObject("SELECT order_status FROM orders WHERE order_id=?", String.class, order)).isEqualTo(approvalFirst ? "ACCEPTED" : "CANCELLED");
            assertThat(jdbc.queryForObject("SELECT payment_status FROM payment WHERE payment_id=?", String.class, payment)).isEqualTo(approvalFirst ? "DONE" : "READY");
            assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?", String.class, order)).containsOnly(approvalFirst ? "CONFIRMED" : "RELEASED");
        } finally { release.countDown(); }
    }

    @Autowired com.ecommerce.project.order.internal.application.usecase.ExpireOrderUseCase expireOrder;
    @Autowired ExpirePaymentUseCaseImpl expirePayment;
    @Autowired jakarta.persistence.EntityManager em;

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"APPROVE,false", "ORDER,false", "PAYMENT,false", "ORDER_APPROVE,false", "HISTORY,false", "APPROVE,true", "ORDER,true", "PAYMENT,true", "HISTORY,true", "HISTORY_APPROVE,false", "APPROVE_PAYMENT,false"})
    @DisplayName("사전 조회와 상위 변경을 가진 만료 경쟁은 최신 상태와 변경 추적을 보존한다")
    void expirationRaceWithPreloadedCaller(String firstAction, boolean rollback) throws Exception {
        // given
        var deadline = jdbc.queryForObject("select expires_at from orders where order_id=?", LocalDateTime.class, order);
        var held = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var loaded = new CountDownLatch(1);
        var begin = new CountDownLatch(1);
        var connectionId = new CompletableFuture<Long>();
        var tx = new TransactionTemplate(manager);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var second = executor.submit(() -> tx.executeWithoutResult(status -> {
                var staleOrder = em.find(com.ecommerce.project.order.internal.domain.Order.class, order);
                var stalePayment = em.find(com.ecommerce.project.payment.internal.domain.Payment.class, payment);
                staleOrder.getItems().size();
                var caller = em.find(com.ecommerce.project.user.internal.domain.User.class, buyer);
                caller.changeName("이전");
                connectionId.complete(jdbc.queryForObject("select connection_id()", Long.class));
                loaded.countDown();
                try { assertThat(begin.await(20, TimeUnit.SECONDS)).isTrue(); }
                catch (InterruptedException ex) { throw new AssertionError(ex); }
                if (firstAction.endsWith("_APPROVE")) {
                    assertThatThrownBy(() -> impl.startApproval(new ApprovePaymentCommand(payment, buyer, key)))
                            .isInstanceOf(com.ecommerce.project.global.exception.BusinessException.class);
                    // A rejected participating call marks the outer transaction rollback-only.
                    return;
                } else if (firstAction.equals("APPROVE_PAYMENT")) {
                    doReturn(deadline.plusHours(1).atZone(clock.getZone()).toInstant()).when(clock).instant();
                    var snapshot = expirePayment.prepare(payment);
                    assertThat(snapshot.status()).isEqualTo(com.ecommerce.project.payment.internal.domain.PaymentStatus.IN_PROGRESS);
                    assertThat(snapshot.queryPg()).isTrue();
                } else if (firstAction.equals("ORDER")) {
                    assertThat(expirePayment.prepare(payment).status()).isEqualTo(com.ecommerce.project.payment.internal.domain.PaymentStatus.EXPIRED);
                } else {
                    assertThat(expireOrder.execute(new com.ecommerce.project.order.internal.application.command.ExpireOrderCommand(order, deadline)).skipped()).isEqualTo(firstAction.startsWith("APPROVE") || firstAction.startsWith("HISTORY"));
                }
                assertThat(em.contains(caller)).isTrue();
                assertThat(caller.getName()).isEqualTo("이전");
                caller.changeName("이후");
                if (rollback) status.setRollbackOnly();
            }));
            assertThat(loaded.await(10, TimeUnit.SECONDS)).isTrue();
            var first = executor.submit(() -> tx.executeWithoutResult(status -> {
                if (firstAction.startsWith("APPROVE")) impl.startApproval(new ApprovePaymentCommand(payment, buyer, key));
                else if (firstAction.startsWith("ORDER")) expireOrder.execute(new com.ecommerce.project.order.internal.application.command.ExpireOrderCommand(order, deadline));
                else if (firstAction.startsWith("HISTORY")) {
                    // A newly committed attempt must be included despite the caller's old snapshot.
                    em.find(com.ecommerce.project.order.internal.domain.Order.class, order, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
                    var history = com.ecommerce.project.payment.internal.domain.Payment.of(order, 100L, UUID.randomUUID().toString(), UUID.randomUUID().toString(), deadline.minusHours(1), deadline.plusHours(1));
                    history.startApproval(UUID.randomUUID().toString());
                    em.persist(history);
                    em.flush();
                } else {
                    doReturn(deadline.plusHours(1).atZone(clock.getZone()).toInstant()).when(clock).instant();
                    expirePayment.prepare(payment);
                }
                held.countDown();
                try { assertThat(release.await(20, TimeUnit.SECONDS)).isTrue(); }
                catch (InterruptedException ex) { throw new AssertionError(ex); }
            }));
            assertThat(held.await(10, TimeUnit.SECONDS)).isTrue();
            if (firstAction.equals("ORDER")) doReturn(deadline.plusHours(1).atZone(clock.getZone()).toInstant()).when(clock).instant();
            begin.countDown();
            // when
            try { recordExpirationWait(connectionId.get(10, TimeUnit.SECONDS)); }
            finally { release.countDown(); }
            first.get(15, TimeUnit.SECONDS);
            if (firstAction.endsWith("_APPROVE")) assertThatThrownBy(() -> second.get(15, TimeUnit.SECONDS)).hasCauseInstanceOf(org.springframework.transaction.UnexpectedRollbackException.class);
            else second.get(15, TimeUnit.SECONDS);
            // then
            System.out.println("EXPIRATION FINAL " + firstAction + " rollback=" + rollback + " " + jdbc.queryForMap("select order_status from orders where order_id=?", order) + " " + jdbc.queryForList("select payment_id,payment_status from payment where order_id=? order by payment_id", order) + " " + jdbc.queryForList("select inventory_reservation_status from inventory_reservation where order_id=?", order));
            assertThat(jdbc.queryForObject("select name from users where user_id=?", String.class, buyer)).isEqualTo(rollback || firstAction.endsWith("_APPROVE") ? "buyer" : "이후");
            assertThat(jdbc.queryForObject("select order_status from orders where order_id=?", String.class, order)).isEqualTo((firstAction.startsWith("APPROVE") || firstAction.startsWith("HISTORY") || (rollback && firstAction.equals("PAYMENT"))) ? "ACCEPTED" : "EXPIRED");
            assertThat(jdbc.queryForObject("select payment_status from payment where payment_id=?", String.class, payment)).isEqualTo(firstAction.startsWith("APPROVE") ? "IN_PROGRESS" : (firstAction.startsWith("HISTORY") || firstAction.equals("ORDER_APPROVE") || (rollback && firstAction.equals("ORDER"))) ? "READY" : "EXPIRED");
            assertThat(jdbc.queryForList("select inventory_reservation_status from inventory_reservation where order_id=?", String.class, order)).containsOnly((firstAction.startsWith("APPROVE") || firstAction.startsWith("HISTORY") || (rollback && firstAction.equals("PAYMENT"))) ? "RESERVED" : "RELEASED");
        } finally { begin.countDown(); release.countDown(); }
    }

    private void recordExpirationWait(long connectionId) throws Exception {
        String url;
        url = dataSource.unwrap(com.zaxxer.hikari.HikariDataSource.class).getJdbcUrl();
        try (var observer = java.sql.DriverManager.getConnection(url, "root", "test");
             var statement = observer.prepareStatement("select r.OBJECT_NAME, r.INDEX_NAME, r.LOCK_DATA, r.LOCK_MODE, b.OBJECT_NAME as blocker_table, b.LOCK_DATA as blocker_key from performance_schema.data_lock_waits w join performance_schema.data_locks r on r.ENGINE_LOCK_ID=w.REQUESTING_ENGINE_LOCK_ID join performance_schema.data_locks b on b.ENGINE_LOCK_ID=w.BLOCKING_ENGINE_LOCK_ID join performance_schema.threads t on t.THREAD_ID=w.REQUESTING_THREAD_ID where t.PROCESSLIST_ID=?")) {
            statement.setLong(1, connectionId);
            boolean waiting = false;
            long limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (System.nanoTime() < limit && !waiting) {
                try (var rows = statement.executeQuery()) {
                    while (rows.next()) {
                        assertThat(rows.getString(1)).isEqualTo("orders");
                        System.out.println("EXPIRATION WAIT " + rows.getString(1) + " " + rows.getString(2) + " " + rows.getString(3) + " " + rows.getString(4) + " -> " + rows.getString(5) + " " + rows.getString(6));
                        waiting = true;
                    }
                }
            }
            assertThat(waiting).isTrue();
            for (String sql : java.util.List.of("select order_id from orders where order_id=" + order + " for update", "select payment_id from payment force index (idx_payment_order_id) where order_id=" + order + " and payment_id > 0 order by payment_id asc limit 1 for update", "select payment_id from payment where payment_id=" + payment + " for update")) {
                try (var explain = observer.createStatement(); var rows = explain.executeQuery("EXPLAIN " + sql)) {
                    System.out.println("SQL " + sql);
                    while (rows.next()) System.out.println("EXPLAIN table=" + rows.getString("table") + " type=" + rows.getString("type") + " key=" + rows.getString("key") + " extra=" + rows.getString("Extra"));
                }
            }
        }
    }

}
