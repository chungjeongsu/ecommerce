package com.ecommerce.project.order;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.ReleaseInventoryReservationApi;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.order.internal.application.command.CancelOrderCommand;
import com.ecommerce.project.order.internal.application.command.CreateOrderCommand;
import com.ecommerce.project.order.internal.application.result.CreateOrderSuccessResult;
import com.ecommerce.project.order.internal.application.usecase.CancelOrderUseCase;
import com.ecommerce.project.order.internal.application.usecase.CreateOrderUseCase;
import com.ecommerce.project.payment.internal.domain.Payment;
import com.ecommerce.project.payment.internal.persist.PaymentRepository;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.persist.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

@MySqlSpringBootTest
class CancelOrderTransactionIntegrationTest {
    @Autowired CancelOrderUseCase cancel;
    @Autowired CreateOrderUseCase create;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired InventoryRepository inventories;
    @Autowired PaymentRepository payments;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager manager;
    @MockitoSpyBean ReleaseInventoryReservationApi release;

    @Test
    @DisplayName("본인의 준비 주문을 취소하면 모든 예약이 함께 해제된다")
    void cancelsAndReleases() {
        // given
        var fixture = order();
        assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
        // when
        var result = cancel.execute(new CancelOrderCommand(fixture.buyer(), fixture.order().orderCode()));
        // then
        assertEquals("CANCELLED", result.status().name());
        assertState(fixture, "CANCELLED", "RELEASED");
    }

    @ParameterizedTest
    @ValueSource(strings = {"IN_PROGRESS", "UNKNOWN", "DONE"})
    @DisplayName("결제 진행 또는 불확실하거나 성공한 이력이 있으면 취소를 차단한다")
    void blockingPaymentPreservesOrderAndReservations(String state) {
        // given
        var fixture = order();
        new TransactionTemplate(manager).executeWithoutResult(s -> {
            var now = LocalDateTime.now();
            String key = UUID.randomUUID().toString();
            var payment = Payment.of(fixture.order().orderId(), 1000L, key, key, now.minusMinutes(1), now.plusMinutes(5));
            payment.startApproval(key);
            if (state.equals("UNKNOWN")) payment.markUnknown();
            if (state.equals("DONE")) payment.complete();
            payments.saveAndFlush(payment);
        });
        // when
        var error = assertThrows(BusinessException.class, () -> cancel.execute(new CancelOrderCommand(fixture.buyer(), fixture.order().orderCode())));
        // then
        assertEquals(HttpStatus.CONFLICT, error.getErrorCode().getStatus());
        assertState(fixture, "ACCEPTED", "RESERVED");
    }

    @Test
    @DisplayName("실제 예약 해제 후 실패하면 주문과 모든 예약이 롤백된다")
    void rollsBackAfterRealRelease() {
        // given
        var fixture = order();
        doAnswer(invocation -> {
            invocation.callRealMethod();
            throw new IllegalStateException("해제 후 실패");
        }).when((ReleaseInventoryReservationApi) AopTestUtils.getUltimateTargetObject(release)).execute(any());
        // when
        assertThrows(IllegalStateException.class, () -> cancel.execute(new CancelOrderCommand(fixture.buyer(), fixture.order().orderCode())));
        // then
        assertState(fixture, "ACCEPTED", "RESERVED");
    }

    @Test
    @DisplayName("이미 취소된 주문은 다시 해제하지 않고 거절한다")
    void rejectsRepeatedCancellation() {
        // given
        var fixture = order();
        var command = new CancelOrderCommand(fixture.buyer(), fixture.order().orderCode());
        cancel.execute(command);
        clearInvocations(release);
        // when
        var error = assertThrows(BusinessException.class, () -> cancel.execute(command));
        // then
        assertEquals(HttpStatus.CONFLICT, error.getErrorCode().getStatus());
        verify(release, never()).execute(any());
        assertState(fixture, "CANCELLED", "RELEASED");
    }

    private record Fixture(long buyer, CreateOrderSuccessResult order) {}

    private Fixture order() {
        long buyer = new TransactionTemplate(manager).execute(s -> users.saveAndFlush(User.of("구매자", UUID.randomUUID() + "@example.com", "$2a$10$" + "a".repeat(53), UserRole.BUYER)).getId());
        long first = variant();
        long second = variant();
        var result = assertInstanceOf(CreateOrderSuccessResult.class, create.execute(new CreateOrderCommand(buyer,
                List.of(new CreateOrderCommand.Item(first, 1, 10000L), new CreateOrderCommand.Item(second, 2, 10000L)))));
        return new Fixture(buyer, result);
    }

    private long variant() {
        return new TransactionTemplate(manager).execute(s -> {
            Product product = Product.of(Math.abs(UUID.randomUUID().getMostSignificantBits()), "테스트상품", null);
            var variant = product.addVariant(10000, List.of());

            products.saveAndFlush(product);
            var preparedInventory = Inventory.of(variant.getId(), 5);
            preparedInventory.resume();
            inventories.saveAndFlush(preparedInventory);
            return variant.getId();
        });
    }

    private void assertState(Fixture fixture, String orderStatus, String reservationStatus) {
        new TransactionTemplate(manager).executeWithoutResult(s -> {
            assertEquals(orderStatus, jdbc.queryForObject("select order_status from orders where order_id = ?", String.class, fixture.order().orderId()));
            var statuses = jdbc.queryForList("select inventory_reservation_status from inventory_reservation where order_id = ?", String.class, fixture.order().orderId());
            assertEquals(List.of(reservationStatus, reservationStatus), statuses);
        });
    }
}
