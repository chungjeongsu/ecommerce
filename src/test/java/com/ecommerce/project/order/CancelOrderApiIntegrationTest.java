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

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

@MySqlSpringBootTest
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CancelOrderApiIntegrationTest {
    @LocalServerPort int port;
    @Autowired CreateOrderUseCase create;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired InventoryRepository inventories;
    @Autowired PaymentRepository payments;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager manager;
    @MockitoSpyBean ReleaseInventoryReservationApi release;

    private int request(String code, String body) throws Exception {
        var req = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/orders/" + code + "/cancel"))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
        return HttpClient.newHttpClient().send(req, HttpResponse.BodyHandlers.ofString()).statusCode();
    }
    private int request(Fixture fixture, long buyer) throws Exception {
        return request(fixture.order().orderCode().toString(), "{\"buyerId\":" + buyer + "}");
    }
    @Test @DisplayName("HTTP 취소 성공과 중복 요청은 주문과 모든 예약 상태를 보존한다")
    void cancelsAndRejectsDuplicate() throws Exception {
        // given
        var fixture = order();
        // when & then
        assertEquals(200, request(fixture, fixture.buyer()));
        assertState(fixture, "CANCELLED", "RELEASED");
        assertEquals(409, request(fixture, fixture.buyer()));
        assertState(fixture, "CANCELLED", "RELEASED");
    }
    @Test @DisplayName("타인과 없는 주문 및 잘못된 입력은 거절한다")
    void rejectsInvalidAndUnauthorized() throws Exception {
        // given
        var fixture = order();
        long other = new TransactionTemplate(manager).execute(s -> users.saveAndFlush(User.of("다른 구매자", UUID.randomUUID() + "@example.com", "$2a$10$" + "a".repeat(53), UserRole.BUYER)).getId());
        // when & then
        assertEquals(403, request(fixture, other));
        assertEquals(404, request(UUID.randomUUID().toString(), "{\"buyerId\":" + fixture.buyer() + "}"));
        for (String body : List.of("{}", "{\"buyerId\":0}", "{\"buyerId\":-1}")) assertEquals(400, request(fixture.order().orderCode().toString(), body));
        assertEquals(400, request("bad", "{\"buyerId\":1}"));
        assertState(fixture, "ACCEPTED", "RESERVED");
    }
    @Test @DisplayName("결제 진행 중에는 HTTP 취소가 차단된다")
    void rejectsPayment() throws Exception {
        // given
        var fixture = order();
        new TransactionTemplate(manager).executeWithoutResult(s -> {
            var now = LocalDateTime.now();
            String key = UUID.randomUUID().toString();
            var payment = Payment.of(fixture.order().orderId(), 1000L, key, key, now.minusMinutes(1), now.plusMinutes(5));
            payment.startApproval(key);
            payments.saveAndFlush(payment);
        });
        // when & then
        assertEquals(409, request(fixture, fixture.buyer()));
        assertState(fixture, "ACCEPTED", "RESERVED");
    }
    @Test @DisplayName("HTTP 취소 중 예약 해제 후 예외가 발생하면 전체 롤백된다")
    void rollsBack() throws Exception {
        // given
        var fixture = order();
        doAnswer(invocation -> { invocation.callRealMethod(); throw new IllegalStateException("해제 후 실패"); })
                .when((ReleaseInventoryReservationApi) AopTestUtils.getUltimateTargetObject(release)).execute(any());
        // when & then
        assertEquals(500, request(fixture, fixture.buyer()));
        assertState(fixture, "ACCEPTED", "RESERVED");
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
