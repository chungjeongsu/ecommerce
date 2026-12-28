package com.ecommerce.project.order;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import com.ecommerce.project.inventory.api.ReserveInventoryApi;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.order.internal.application.command.CreateOrderCommand;
import com.ecommerce.project.order.internal.application.result.CreateOrderFailureResult;
import com.ecommerce.project.order.internal.application.result.CreateOrderSuccessResult;
import com.ecommerce.project.order.internal.application.usecase.CreateOrderUseCase;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.persist.UserRepository;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.test.util.AopTestUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

@MySqlSpringBootTest
class CreateOrderTransactionIntegrationTest {
    @Autowired CreateOrderUseCase useCase;
    @MockitoSpyBean ReserveInventoryApi reserveInventory;
    @Autowired UserRepository users;
    @Autowired ProductRepository products;
    @Autowired InventoryRepository inventories;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;

    @Test
    @DisplayName("여러 상품의 주문과 연결된 재고 예약이 함께 커밋된다")
    void commitsOrderItemsAndReservations() {
        // given
        long buyer = buyer();
        long first = variant("첫상품", 5);
        long second = variant("둘상품", 8);
        assertTrue(AopUtils.isAopProxy(useCase));
        assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
        // when
        var result = assertInstanceOf(CreateOrderSuccessResult.class, useCase.execute(new CreateOrderCommand(buyer,
                List.of(new CreateOrderCommand.Item(first, 3), new CreateOrderCommand.Item(second, 4)))));
        // then
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertEquals("READY", jdbc.queryForObject("select order_status from orders where order_id = ?", String.class, result.orderId()));
            var rows = jdbc.queryForList("select i.variant_id, i.product_name, i.option_combination, i.unit_price, i.quantity, r.order_id, r.order_item_id, i.order_item_id as item_id, r.quantity as reserved_quantity, r.inventory_reservation_status from order_item i join inventory v on v.variant_id = i.variant_id join inventory_reservation r on r.inventory_id = v.inventory_id and r.order_item_id = i.order_item_id where i.order_id = ? order by i.variant_id", result.orderId());
            assertEquals(2, rows.size());
            for (var row : rows) {
                long variant = ((Number) row.get("variant_id")).longValue();
                assertTrue(variant == first || variant == second);
                assertEquals(variant == first ? "첫상품" : "둘상품", row.get("product_name"));
                assertEquals("", row.get("option_combination"));
                assertEquals(10000L, ((Number) row.get("unit_price")).longValue());
                assertEquals(variant == first ? 3 : 4, ((Number) row.get("quantity")).intValue());
                assertEquals(result.orderId(), ((Number) row.get("order_id")).longValue());
                assertEquals(row.get("item_id"), row.get("order_item_id"));
                assertEquals(row.get("quantity"), row.get("reserved_quantity"));
                assertEquals("RESERVED", row.get("inventory_reservation_status"));
            }
            assertEquals(2, jdbc.queryForObject("select count(*) from order_item where order_id = ?", Integer.class, result.orderId()));
            assertEquals(2, jdbc.queryForObject("select count(*) from inventory_reservation where order_id = ?", Integer.class, result.orderId()));
        });
    }

    @Test
    @DisplayName("여러 재고 부족을 모두 반환하고 주문과 예약을 롤백한다")
    void returnsAllShortagesAndRollsBack() {
        // given
        long buyer = buyer();
        long enough = variant("충분상품", 5);
        long first = variant("부족상품일", 1);
        long second = variant("부족상품이", 2);
        var before = counts();
        assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
        // when
        var result = assertInstanceOf(CreateOrderFailureResult.class, useCase.execute(new CreateOrderCommand(buyer,
                List.of(new CreateOrderCommand.Item(enough, 2), new CreateOrderCommand.Item(first, 3), new CreateOrderCommand.Item(second, 4)))));
        // then
        assertEquals(2, result.shortages().size());
        assertTrue(result.shortages().contains(new CreateOrderFailureResult.Shortage(first, "부족상품일", 3, 1)));
        assertTrue(result.shortages().contains(new CreateOrderFailureResult.Shortage(second, "부족상품이", 4, 2)));
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertEquals(before, counts());
            for (long id : List.of(enough, first, second)) {
                Inventory inventory = inventories.findByVariantId(id).orElseThrow();
                assertEquals(id == enough ? 5 : id == first ? 1 : 2, inventory.getTotalQuantity());
                assertEquals(0, inventory.getReservedQuantity());
                assertTrue(inventory.getReservations().isEmpty());
            }
        });
    }

    @Test
    @DisplayName("예약 후 예외가 발생하면 주문과 예약이 모두 롤백된다")
    void rollsBackAfterReservationException() {
        // given
        long buyer = buyer();
        long id = variant("예외상품", 5);
        var before = counts();
        doAnswer(invocation -> {
            var result = invocation.callRealMethod();
            assertTrue(((com.ecommerce.project.inventory.api.response.ReserveInventoryRes) result).reserved());
            throw new IllegalStateException("controlled reservation failure");
        }).when((ReserveInventoryApi) AopTestUtils.getUltimateTargetObject(reserveInventory)).execute(any());
        // when & then
        assertThrows(IllegalStateException.class, () -> useCase.execute(new CreateOrderCommand(buyer,
                List.of(new CreateOrderCommand.Item(id, 2)))));
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertEquals(before, counts());
            Inventory inventory = inventories.findByVariantId(id).orElseThrow();
            assertEquals(5, inventory.getAvailableQuantity());
            assertEquals(0, inventory.getReservedQuantity());
            assertTrue(inventory.getReservations().isEmpty());
        });
    }

    @Test
    @DisplayName("마지막 재고를 동시에 주문하면 한 주문만 예약된다")
    void onlyOneConcurrentOrderReservesLastStock() throws Exception {
        // given
        long buyer = buyer();
        long id = variant("경합상품", 1);
        var before = counts();
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        doAnswer(invocation -> {
            ready.countDown();
            if (!ready.await(30, TimeUnit.SECONDS)) throw new AssertionError("예약 단계 대기 실패");
            return invocation.callRealMethod();
        }).when((ReserveInventoryApi) AopTestUtils.getUltimateTargetObject(reserveInventory)).execute(any());
        var executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Object> order = () -> {
                if (!start.await(30, TimeUnit.SECONDS)) throw new AssertionError("시작 대기 실패");
                return useCase.execute(new CreateOrderCommand(buyer, List.of(new CreateOrderCommand.Item(id, 1))));
            };
            var first = executor.submit(order);
            var second = executor.submit(order);
            // when
            start.countDown();
            var results = List.of(first.get(60, TimeUnit.SECONDS), second.get(60, TimeUnit.SECONDS));
            // then
            assertEquals(1, results.stream().filter(CreateOrderSuccessResult.class::isInstance).count());
            assertEquals(1, results.stream().filter(CreateOrderFailureResult.class::isInstance).count());
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                var after = counts();
                for (int i = 0; i < 3; i++) assertEquals(before.get(i) + 1, after.get(i));
                Inventory inventory = inventories.findByVariantId(id).orElseThrow();
                assertEquals(1, inventory.getReservedQuantity());
                assertEquals(0, inventory.getAvailableQuantity());
                assertEquals(1, jdbc.queryForObject("select coalesce(sum(r.quantity), 0) from inventory_reservation r join inventory v on v.inventory_id = r.inventory_id where v.variant_id = ? and r.inventory_reservation_status = 'RESERVED'", Integer.class, id));
            });
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    private List<Integer> counts() {
        return List.of(jdbc.queryForObject("select count(*) from orders", Integer.class),
                jdbc.queryForObject("select count(*) from order_item", Integer.class),
                jdbc.queryForObject("select count(*) from inventory_reservation", Integer.class));
    }

    private long buyer() {
        return new TransactionTemplate(transactionManager).execute(status -> users.saveAndFlush(User.of("구매자",
                UUID.randomUUID() + "@example.com", "$2a$10$" + "a".repeat(53), UserRole.BUYER)).getId());
    }

    private long variant(String name, int quantity) {
        return new TransactionTemplate(transactionManager).execute(status -> {
            Product product = Product.of(Math.abs(UUID.randomUUID().getMostSignificantBits()), name, null);
            var variant = product.addVariant(10000, List.of());
            product.activateVariant(variant);
            product.changeStatus(ProductStatus.ON_SALE);
            products.saveAndFlush(product);
            inventories.saveAndFlush(Inventory.of(variant.getId(), quantity));
            return variant.getId();
        });
    }
}
