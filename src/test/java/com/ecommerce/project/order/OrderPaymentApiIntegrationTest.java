package com.ecommerce.project.order;

import static org.junit.jupiter.api.Assertions.*;

import com.ecommerce.project.order.api.*;
import com.ecommerce.project.order.api.request.*;
import com.ecommerce.project.order.internal.domain.*;
import com.ecommerce.project.order.internal.persist.OrderRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.order.internal.application.command.CancelOrderCommand;
import com.ecommerce.project.order.internal.application.usecase.CancelOrderUseCase;
import org.springframework.http.HttpStatus;
import com.ecommerce.project.inventory.api.ConfirmInventoryReservationApi;
import com.ecommerce.project.inventory.api.ReleaseInventoryReservationApi;
import com.ecommerce.project.inventory.api.request.ConfirmInventoryReservationReq;
import com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.order.api.ApplyOrderPaymentResultApi;
import com.ecommerce.project.order.api.PrepareOrderPaymentResultApi;
import com.ecommerce.project.order.api.request.ApplyOrderPaymentResultReq;
import com.ecommerce.project.order.api.request.ApplyOrderPaymentResultReq.Outcome;
import com.ecommerce.project.order.api.request.PrepareOrderPaymentResultReq;
import com.ecommerce.project.payment.internal.domain.Payment;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.persist.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.transaction.IllegalTransactionStateException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@MySqlSpringBootTest
@AutoConfigureMockMvc
class OrderPaymentApiIntegrationTest {
    @Autowired GetPaymentOrderApi get;
    @Autowired PrepareOrderPaymentResultApi prepareOrderPaymentResultApi;
    @Autowired ApplyOrderPaymentResultApi applyOrderPaymentResultApi;
    @Autowired ConfirmInventoryReservationApi confirmInventoryReservationApi;
    @Autowired ReleaseInventoryReservationApi releaseInventoryReservationApi;
    @Autowired CancelOrderUseCase cancelOrderUseCase;
    @Autowired OrderRepository orders;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired InventoryRepository inventories;
    @Autowired PaymentRepository payments;
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;
    @MockitoBean Clock clock;

    @BeforeEach
    void setClock() {
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        when(clock.instant()).thenReturn(Instant.parse("2026-01-01T00:00:00Z"));
    }



    @Test
    @DisplayName("결제 진행 중 일반 취소는 거절되지만 확정 실패는 주문과 예약을 종료한다")
    void confirmedFailureDiffersFromOrdinaryCancellation() throws Exception {
        // given
        var tx = new TransactionTemplate(transactionManager);
        long buyer = tx.execute(s -> users.saveAndFlush(User.of("구매자", UUID.randomUUID() + "@example.com", "$2a$10$" + "a".repeat(53), UserRole.BUYER)).getId());
        long variant = tx.execute(s -> {
            Product product = Product.of(1L, "테스트상품", null);
            var item = product.addVariant(10000, List.of());

            products.saveAndFlush(product);
            var preparedInventory = Inventory.of(item.getId(), 10);
            preparedInventory.resume();
            inventories.saveAndFlush(preparedInventory);
            return item.getId();
        });
        mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON)
                .content(("{\"buyerId\":%d,\"items\":[{\"variantId\":%d,\"expectedUnitPrice\":10000,\"quantity\":2}]}").formatted(buyer, variant)))
                .andExpect(status().isCreated());
        var row = jdbc.queryForMap("select order_id, expires_at from orders where buyer_id=?", buyer);
        long orderId = ((Number) row.get("order_id")).longValue();
        LocalDateTime deadline = (LocalDateTime) row.get("expires_at");
        UUID orderCode = tx.execute(s -> orders.findById(orderId).orElseThrow().getOrderCode());
        long paymentId = tx.execute(s -> {
            Payment payment = Payment.of(orderId, 20000, UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                    LocalDateTime.now(clock), deadline.plusMinutes(1));
            payment.startApproval(UUID.randomUUID().toString());
            return payments.saveAndFlush(payment).getId();
        });

        // when
        var error = assertThrows(BusinessException.class, () -> cancelOrderUseCase.execute(new CancelOrderCommand(buyer, orderCode)));
        // then
        assertEquals(HttpStatus.CONFLICT, error.getErrorCode().getStatus());
        tx.executeWithoutResult(s -> {
            assertEquals("ACCEPTED", jdbc.queryForObject("select order_status from orders where order_id=?", String.class, orderId));
            assertEquals("IN_PROGRESS", jdbc.queryForObject("select payment_status from payment where payment_id=?", String.class, paymentId));
            assertEquals("RESERVED", jdbc.queryForObject("select inventory_reservation_status from inventory_reservation where order_id=?", String.class, orderId));
        });

        // when
        tx.executeWithoutResult(s -> {
            prepareOrderPaymentResultApi.execute(new PrepareOrderPaymentResultReq(orderId));
            payments.findById(paymentId).orElseThrow().abort();
            assertTrue(applyOrderPaymentResultApi.execute(new ApplyOrderPaymentResultReq(orderId, Outcome.CANCELLED, 20000, LocalDateTime.now(clock))).changed());
            releaseInventoryReservationApi.execute(new ReleaseInventoryReservationReq(orderId));
        });
        // then
        tx.executeWithoutResult(s -> {
            assertEquals("CANCELLED", jdbc.queryForObject("select order_status from orders where order_id=?", String.class, orderId));
            assertEquals("ABORTED", jdbc.queryForObject("select payment_status from payment where payment_id=?", String.class, paymentId));
            assertEquals("RELEASED", jdbc.queryForObject("select inventory_reservation_status from inventory_reservation where order_id=?", String.class, orderId));
        });
    }




    @Test
    @DisplayName("결제 주문 조회는 실제 주문 항목 식별자 옵션 수량을 반환한다")
    void paymentOrderContainsActualItems() {
        // given
        var tx = new TransactionTemplate(transactionManager);
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        Long id = tx.execute(s -> orders.saveAndFlush(Order.of(UUID.randomUUID(), 10L,
                List.of(OrderItem.of(7L, "상품", null, 10000, 2)), now, now.plusMinutes(10))).getId());
        // when
        var result = tx.execute(s -> get.execute(new GetPaymentOrderReq(id)));
        // then
        assertEquals(1, result.items().size());
        assertEquals(7L, result.items().getFirst().variantId());
        assertEquals(2, result.items().getFirst().quantity());
        assertEquals(tx.execute(s -> orders.findById(id).orElseThrow().getItems().getFirst().getId()), result.items().getFirst().orderItemId());
    }
    @ParameterizedTest
    @EnumSource(Outcome.class)
    @DisplayName("확정 결제 결과에 따라 주문과 결제 및 재고 예약이 함께 완료된다")
    void appliesPaymentResult(Outcome outcome) throws Exception {
        // given
        var tx = new TransactionTemplate(transactionManager);
        long buyer = tx.execute(s -> users.saveAndFlush(User.of("구매자", UUID.randomUUID() + "@example.com", "$2a$10$" + "a".repeat(53), UserRole.BUYER)).getId());
        long variant = tx.execute(s -> {
            Product product = Product.of(1L, "테스트상품", null);
            var item = product.addVariant(10000, List.of());

            products.saveAndFlush(product);
            var preparedInventory = Inventory.of(item.getId(), 10);
            preparedInventory.resume();
            inventories.saveAndFlush(preparedInventory);
            return item.getId();
        });
        mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON)
                .content(("{\"buyerId\":%d,\"items\":[{\"variantId\":%d,\"expectedUnitPrice\":10000,\"quantity\":2}]}").formatted(buyer, variant)))
                .andExpect(status().isCreated());
        var row = jdbc.queryForMap("select order_id, expires_at from orders where buyer_id=?", buyer);
        long orderId = ((Number) row.get("order_id")).longValue();
        LocalDateTime deadline = (LocalDateTime) row.get("expires_at");
        long paymentId = tx.execute(s -> {
            Payment payment = Payment.of(orderId, 20000, UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                    LocalDateTime.now(clock), deadline.plusMinutes(1));
            payment.startApproval(UUID.randomUUID().toString());
            return payments.saveAndFlush(payment).getId();
        });

        // when
        tx.executeWithoutResult(s -> {
            prepareOrderPaymentResultApi.execute(new PrepareOrderPaymentResultReq(orderId));
            Payment payment = payments.findById(paymentId).orElseThrow();
            switch (outcome) {
                case CANCELLED -> payment.abort();
                case EXPIRED -> payment.expireByPgConfirmation();
            }
            var result = applyOrderPaymentResultApi.execute(new ApplyOrderPaymentResultReq(orderId, outcome, 20000,
                    outcome == Outcome.EXPIRED ? deadline : LocalDateTime.now(clock)));
            assertTrue(result.changed());
            if (result.changed()) {
                releaseInventoryReservationApi.execute(new ReleaseInventoryReservationReq(orderId));
            }
        });

        // 중복 결과는 재고 후속 처리를 다시 호출하지 않는다.
        var beforeOrder = jdbc.queryForMap("select * from orders where order_id=?", orderId);
        var beforePayment = jdbc.queryForMap("select * from payment where payment_id=?", paymentId);
        var beforeReservation = jdbc.queryForList("select * from inventory_reservation where order_id=?", orderId);
        var beforeInventory = jdbc.queryForMap("select * from inventory where variant_id=?", variant);
        tx.executeWithoutResult(s -> {
            prepareOrderPaymentResultApi.execute(new PrepareOrderPaymentResultReq(orderId));
            var repeated = applyOrderPaymentResultApi.execute(new ApplyOrderPaymentResultReq(orderId, outcome, 20000,
                    outcome == Outcome.EXPIRED ? deadline : LocalDateTime.now(clock)));
            assertFalse(repeated.changed());
            if (repeated.changed()) {
                releaseInventoryReservationApi.execute(new ReleaseInventoryReservationReq(orderId));
            }
        });
        assertThat(jdbc.queryForMap("select * from orders where order_id=?", orderId)).usingRecursiveComparison().isEqualTo(beforeOrder);
        assertThat(jdbc.queryForMap("select * from payment where payment_id=?", paymentId)).usingRecursiveComparison().isEqualTo(beforePayment);
        assertThat(jdbc.queryForList("select * from inventory_reservation where order_id=?", orderId)).usingRecursiveComparison().isEqualTo(beforeReservation);
        assertThat(jdbc.queryForMap("select * from inventory where variant_id=?", variant)).usingRecursiveComparison().isEqualTo(beforeInventory);

        // then
        tx.executeWithoutResult(s -> {
            assertEquals(outcome.name(), jdbc.queryForObject("select order_status from orders where order_id=?", String.class, orderId));
            String paymentStatus = switch (outcome) { case CANCELLED -> "ABORTED"; case EXPIRED -> "EXPIRED"; };
            assertEquals(paymentStatus, jdbc.queryForObject("select payment_status from payment where payment_id=?", String.class, paymentId));
            assertEquals("RELEASED", jdbc.queryForObject("select inventory_reservation_status from inventory_reservation where order_id=?", String.class, orderId));
            assertEquals(10, jdbc.queryForObject("select total_quantity from inventory where variant_id=?", Integer.class, variant));
            assertEquals(10, jdbc.queryForObject(
                    "select i.total_quantity - (select coalesce(sum(r.quantity), 0) from inventory_reservation r where r.inventory_id=i.inventory_id and r.inventory_reservation_status in ('RESERVED','CONFIRMED')) from inventory i where i.variant_id=?",
                    Integer.class, variant));
        });
    }

    @ParameterizedTest
    @EnumSource(Outcome.class)
    @DisplayName("결제 결과와 재고 처리 후 실패하면 모든 변경이 롤백된다")
    void rollbackAfterAllChanges(Outcome outcome) throws Exception {
        // given
        var tx = new TransactionTemplate(transactionManager);
        long buyer = tx.execute(s -> users.saveAndFlush(User.of("구매자", UUID.randomUUID() + "@example.com", "$2a$10$" + "a".repeat(53), UserRole.BUYER)).getId());
        long variant = tx.execute(s -> {
            Product product = Product.of(1L, "테스트상품", null);
            var item = product.addVariant(10000, List.of());

            products.saveAndFlush(product);
            var preparedInventory = Inventory.of(item.getId(), 10);
            preparedInventory.resume();
            inventories.saveAndFlush(preparedInventory);
            return item.getId();
        });
        mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON)
                .content(("{\"buyerId\":%d,\"items\":[{\"variantId\":%d,\"expectedUnitPrice\":10000,\"quantity\":2}]}").formatted(buyer, variant)))
                .andExpect(status().isCreated());
        var row = jdbc.queryForMap("select order_id, expires_at from orders where buyer_id=?", buyer);
        long orderId = ((Number) row.get("order_id")).longValue();
        LocalDateTime deadline = (LocalDateTime) row.get("expires_at");
        long paymentId = tx.execute(s -> {
            Payment payment = Payment.of(orderId, 20000, UUID.randomUUID().toString(), UUID.randomUUID().toString(),
                    LocalDateTime.now(clock), deadline.plusMinutes(1));
            payment.startApproval(UUID.randomUUID().toString());
            return payments.saveAndFlush(payment).getId();
        });

        var before = tx.execute(s -> List.of(
                jdbc.queryForMap("select * from orders where order_id=?", orderId),
                jdbc.queryForMap("select * from payment where payment_id=?", paymentId),
                jdbc.queryForList("select * from inventory_reservation where order_id=?", orderId),
                jdbc.queryForMap("select * from inventory where variant_id=?", variant)));

        // when
        assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(s -> {
            prepareOrderPaymentResultApi.execute(new PrepareOrderPaymentResultReq(orderId));
            Payment payment = payments.findById(paymentId).orElseThrow();
            switch (outcome) {
                case CANCELLED -> payment.abort();
                case EXPIRED -> payment.expireByPgConfirmation();
            }
            var result = applyOrderPaymentResultApi.execute(new ApplyOrderPaymentResultReq(orderId, outcome, 20000,
                    outcome == Outcome.EXPIRED ? deadline : LocalDateTime.now(clock)));
            assertTrue(result.changed());
            releaseInventoryReservationApi.execute(new ReleaseInventoryReservationReq(orderId));
            throw new IllegalStateException("force rollback");
        }));

        // then
        tx.executeWithoutResult(s -> {
            var after = List.of(
                    jdbc.queryForMap("select * from orders where order_id=?", orderId),
                    jdbc.queryForMap("select * from payment where payment_id=?", paymentId),
                    jdbc.queryForList("select * from inventory_reservation where order_id=?", orderId),
                    jdbc.queryForMap("select * from inventory where variant_id=?", variant));
            assertThat(after).usingRecursiveComparison().isEqualTo(before);
            assertEquals("ACCEPTED", jdbc.queryForObject("select order_status from orders where order_id=?", String.class, orderId));
            assertEquals("IN_PROGRESS", jdbc.queryForObject("select payment_status from payment where payment_id=?", String.class, paymentId));
            assertEquals("RESERVED", jdbc.queryForObject("select inventory_reservation_status from inventory_reservation where order_id=?", String.class, orderId));
            assertEquals(10, jdbc.queryForObject("select total_quantity from inventory where variant_id=?", Integer.class, variant));
        });
    }
    @Test
    @DisplayName("결과 반영 API는 호출자 트랜잭션이 없으면 거절한다")
    void requiresCallerTransaction() {
        // given
        var request = new ApplyOrderPaymentResultReq(1L, Outcome.CANCELLED, 0, LocalDateTime.now(clock));
        // when & then
        assertThrows(IllegalTransactionStateException.class, () -> applyOrderPaymentResultApi.execute(request));
    }


    @Autowired CancelOrderByPaymentApi cancel;
    @Autowired ExpireOrderByPaymentApi expire;

    @Test
    @DisplayName("상위 트랜잭션이 실패하면 취소 만료가 각각 롤백된다")
    void transitionsRollbackWithCaller() {
        // given
        var tx = new TransactionTemplate(transactionManager);
        var now = LocalDateTime.of(2026, 1, 1, 0, 0);
        Long id = tx.execute(s -> orders.save(Order.of(UUID.randomUUID(), 10L, List.of(OrderItem.of(1L, "상품", null, 10000, 1)), now, now.plusMinutes(10))).getId());
        List<Runnable> changes = List.of(() -> cancel.execute(new CancelOrderByPaymentReq(id)), () -> expire.execute(new ExpireOrderByPaymentReq(id, now.plusMinutes(10))));
        // when & then
        for (Runnable change : changes) {
            assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(s -> { change.run(); orders.flush(); throw new IllegalStateException(); }));
            assertEquals(OrderStatus.ACCEPTED, tx.execute(s -> orders.findById(id).orElseThrow().getStatus()));
        }
    }

}
