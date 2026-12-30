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
class RetryPaymentIntegrationTest {
    @Autowired RetryPaymentUseCase retry;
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
        jdbc.update("UPDATE payment SET payment_status='ABORTED', pg_payment_key=? WHERE payment_id=?", key, payment);
    }
    @Test
    @DisplayName("새 결제를 저장해도 원본 전체 이력을 유지하고 새 승인 성공은 예약을 한 번만 확정한다")
    void preservesHistoryAndConfirmsOnce() {
        // given
        var before = jdbc.queryForMap("SELECT * FROM payment WHERE payment_id=?", payment);
        // when
        var result = retry.execute(new RetryPaymentCommand(buyer, payment));
        // then
        assertThat(result.paymentId()).isNotEqualTo(payment);
        assertThat(result.pgOrderId()).isNotEqualTo(before.get("pg_order_id"));
        assertThat(jdbc.queryForObject("SELECT pg_approval_idempotency_key FROM payment WHERE payment_id=?", String.class, result.paymentId()))
                .isNotEqualTo(before.get("pg_approval_idempotency_key"));
        assertThat(jdbc.queryForMap("SELECT * FROM payment WHERE payment_id=?", payment)).isEqualTo(before);
        assertThat(result.amount()).isEqualTo(100);
        var processing = impl.startApproval(new ApprovePaymentCommand(result.paymentId(), buyer, "retry-" + key)).processing();
        var pgResult = new PgPaymentRes(processing.pgPaymentKey(), processing.pgOrderId(), processing.amount(), PgPaymentRes.Status.SUCCESS, "DONE");
        clearInvocations(confirmApi);
        impl.applyResult(processing, pgResult);
        impl.applyResult(processing, pgResult);
        verify(confirmApi, times(1)).execute(any());
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?", String.class, order)).containsExactly("CONFIRMED", "CONFIRMED");
        assertThat(jdbc.queryForMap("SELECT * FROM payment WHERE payment_id=?", payment)).isEqualTo(before);
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"CANCELLED", "EXPIRED"})
    @DisplayName("종료된 주문과 해제된 예약은 재시도로 되살리지 않는다")
    void rejectsClosedOrder(String status) {
        // given
        jdbc.update("UPDATE orders SET order_status=? WHERE order_id=?", status, order);
        jdbc.update("UPDATE inventory_reservation SET inventory_reservation_status='RELEASED' WHERE order_id=?", order);
        // when & then
        assertThatThrownBy(() -> retry.execute(new RetryPaymentCommand(buyer, payment))).isInstanceOf(com.ecommerce.project.global.exception.BusinessException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM payment WHERE order_id=?", Long.class, order)).isEqualTo(1);
        assertThat(jdbc.queryForList("SELECT inventory_reservation_status FROM inventory_reservation WHERE order_id=?", String.class, order)).containsExactly("RELEASED", "RELEASED");
    }

    @Test
    @DisplayName("재시도는 주문 잠금 커밋 이후 최신 성공 이력을 보고 생성을 거부한다")
    void serializesWithCompletion() throws Exception {
        // given
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var completion = executor.submit(() -> new TransactionTemplate(manager).executeWithoutResult(s -> {
                jdbc.queryForObject("SELECT order_id FROM orders WHERE order_id=? FOR UPDATE", Long.class, order);
                jdbc.update("UPDATE payment SET payment_status='DONE' WHERE payment_id=?", payment);
                locked.countDown();
                try { if (!release.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("timeout"); }
                catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw new IllegalStateException(ex); }
            }));
            assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
            // when
            var competing = executor.submit(() -> retry.execute(new RetryPaymentCommand(buyer, payment)));
            // then
            org.junit.jupiter.api.Assertions.assertThrows(TimeoutException.class, () -> competing.get(300, TimeUnit.MILLISECONDS));
            release.countDown();
            completion.get(10, TimeUnit.SECONDS);
            var failure = org.junit.jupiter.api.Assertions.assertThrows(ExecutionException.class, () -> competing.get(10, TimeUnit.SECONDS));
            assertThat(failure.getCause()).isInstanceOf(com.ecommerce.project.global.exception.BusinessException.class);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM payment WHERE order_id=?", Long.class, order)).isEqualTo(1);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"MISSING", "CONFIRMED", "RELEASED", "QUANTITY"})
    @DisplayName("예약 오류는 신규 생성과 재시도를 롤백하고 원본 결제 이력을 보존한다")
    void invalidReservationRollsBackNewAttempts(String fault) {
        // given
        if (fault.equals("MISSING")) jdbc.update("DELETE FROM inventory_reservation WHERE order_id=? LIMIT 1", order);
        else if (fault.equals("QUANTITY")) jdbc.update("UPDATE inventory_reservation SET quantity=2 WHERE order_id=? LIMIT 1", order);
        else jdbc.update("UPDATE inventory_reservation SET inventory_reservation_status=? WHERE order_id=? LIMIT 1", fault, order);
        var before = jdbc.queryForList("SELECT * FROM payment WHERE order_id=? ORDER BY payment_id", order);
        clearInvocations(pg);
        // when & then
        assertThatThrownBy(() -> retry.execute(new RetryPaymentCommand(buyer,payment))).isInstanceOf(com.ecommerce.project.global.exception.BusinessException.class);
        assertThatThrownBy(() -> create.execute(new CreatePaymentCommand(buyer,order,100))).isInstanceOf(com.ecommerce.project.global.exception.BusinessException.class);
        assertThat(jdbc.queryForList("SELECT * FROM payment WHERE order_id=? ORDER BY payment_id", order)).isEqualTo(before);
        verifyNoInteractions(pg);
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"DONE", "IN_PROGRESS", "UNKNOWN"})
    @DisplayName("전체 이력의 완료 또는 처리 중 결제는 추가 생성을 차단한다")
    void creationRejectsBlockingHistory(String status) {
        // given
        jdbc.update("UPDATE payment SET payment_status=? WHERE payment_id=?", status, payment);
        var before = jdbc.queryForList("SELECT * FROM payment WHERE order_id=?", order);
        clearInvocations(pg);
        // when & then
        assertThatThrownBy(() -> create.execute(new CreatePaymentCommand(buyer,order,100))).isInstanceOf(com.ecommerce.project.global.exception.BusinessException.class);
        assertThat(jdbc.queryForList("SELECT * FROM payment WHERE order_id=?", order)).isEqualTo(before);
        verifyNoInteractions(pg);
    }
}
