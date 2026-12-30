package com.ecommerce.project.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.api.ReserveInventoryApi;
import com.ecommerce.project.inventory.api.request.ReserveInventoryReq;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.exception.InventoryErrorCode;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@MySqlSpringBootTest
class ReserveInventoryApiIntegrationTest {
    @Autowired private ReserveInventoryApi api;
    @Autowired private ProductRepository productRepository;
    @Autowired private InventoryRepository inventoryRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PlatformTransactionManager transactionManager;

    @Test
    @DisplayName("주문의 모든 항목을 Inventory에 원자적으로 예약한다")
    void reserves_all_order_items() {
        // given
        Long firstVariantId = createOrderableVariantWithInventory(5);
        Long secondVariantId = createOrderableVariantWithInventory(8);
        long orderId = uniqueId();

        // when
        var response = api.execute(new ReserveInventoryReq(orderId, List.of(
                new ReserveInventoryReq.OrderItem(uniqueId(), firstVariantId, 3),
                new ReserveInventoryReq.OrderItem(uniqueId(), secondVariantId, 4))));

        // then
        assertTrue(response.reserved());
        assertTrue(response.shortages().isEmpty());
        assertEquals(3, readInventory(firstVariantId)[1]);
        assertEquals(4, readInventory(secondVariantId)[1]);
    }

    @Test
    @DisplayName("하나라도 재고가 부족하면 모든 항목의 예약을 생성하지 않는다")
    void rolls_back_entire_order_when_one_item_is_short() {
        // given
        Long firstVariantId = createOrderableVariantWithInventory(5);
        Long secondVariantId = createOrderableVariantWithInventory(1);

        // when
        var response = api.execute(new ReserveInventoryReq(uniqueId(), List.of(
                new ReserveInventoryReq.OrderItem(uniqueId(), firstVariantId, 3),
                new ReserveInventoryReq.OrderItem(uniqueId(), secondVariantId, 2))));

        // then
        assertFalse(response.reserved());
        assertEquals(1, response.shortages().size());
        assertEquals(secondVariantId, response.shortages().getFirst().variantId());
        assertEquals(2, response.shortages().getFirst().requestedQuantity());
        assertEquals(1, response.shortages().getFirst().availableQuantity());
        assertEquals(0, readInventory(firstVariantId)[1]);
        assertEquals(0, readInventory(secondVariantId)[1]);
    }

    @Test
    @DisplayName("예약 저장 도중 실제 데이터베이스 오류가 나면 모든 예약과 수량을 롤백한다")
    void rolls_back_all_inventory_reservations_when_database_save_fails() {
        // given
        Long firstVariantId = createOrderableVariantWithInventory(5);
        Long secondVariantId = createOrderableVariantWithInventory(8);
        Long sentinelVariantId = createOrderableVariantWithInventory(5);
        long orderId = uniqueId();
        long conflictingOrderItemId = uniqueId();
        new TransactionTemplate(transactionManager).execute(status -> {
            Inventory sentinelInventory = inventoryRepository.findByVariantId(sentinelVariantId).orElseThrow();
            sentinelInventory.reserve(uniqueId(), conflictingOrderItemId, 1);
            inventoryRepository.saveAndFlush(sentinelInventory);
            return null;
        });
        String constraintName = "uk_test_reservation_order_item_" + UUID.randomUUID().toString().replace("-", "");
        jdbcTemplate.execute("ALTER TABLE inventory_reservation ADD CONSTRAINT " + constraintName
                + " UNIQUE (order_item_id)");

        try {
            // when
            RuntimeException error = assertThrows(RuntimeException.class, () -> api.execute(new ReserveInventoryReq(
                    orderId, List.of(
                    new ReserveInventoryReq.OrderItem(uniqueId(), firstVariantId, 3),
                    new ReserveInventoryReq.OrderItem(conflictingOrderItemId, secondVariantId, 4)))));

            // then
            assertTrue(hasCauseMessage(error, constraintName));
        } finally {
            jdbcTemplate.execute("DROP INDEX " + constraintName + " ON inventory_reservation");
        }

        int[] firstInventoryState = readInventory(firstVariantId);
        int[] secondInventoryState = readInventory(secondVariantId);
        assertEquals(0, firstInventoryState[1]);
        assertEquals(0, firstInventoryState[2]);
        assertEquals(5, firstInventoryState[0]);
        assertEquals(0, secondInventoryState[1]);
        assertEquals(0, secondInventoryState[2]);
        assertEquals(8, secondInventoryState[0]);
    }

    @Test
    @DisplayName("판매 중이 아닌 상품의 Variant는 예약할 수 없다")
    void rejects_variant_from_product_that_is_not_on_sale() {
        // given
        Long variantId = createStoppedVariantWithInventory(5);
        new org.springframework.transaction.support.TransactionTemplate(transactionManager).executeWithoutResult(tx -> {
            var product = productRepository.findByVariantIdForChange(variantId).orElseThrow();
            product.delete();
        });

        // when & then
        BusinessException error = assertThrows(BusinessException.class, () -> api.execute(new ReserveInventoryReq(
                uniqueId(), List.of(new ReserveInventoryReq.OrderItem(uniqueId(), variantId, 1)))));
        assertEquals(org.springframework.http.HttpStatus.CONFLICT, error.getErrorCode().getStatus());
        assertEquals(0, readInventory(variantId)[1]);
    }

    @Test
    @DisplayName("같은 주문과 Inventory의 중복 예약은 주문상품 ID가 달라도 거부한다")
    void rejects_duplicate_order_inventory_reservation() {
        // given
        Long variantId = createOrderableVariantWithInventory(5);
        long orderId = uniqueId();
        api.execute(new ReserveInventoryReq(orderId,
                List.of(new ReserveInventoryReq.OrderItem(uniqueId(), variantId, 1))));

        // when & then
        BusinessException error = assertThrows(BusinessException.class, () -> api.execute(new ReserveInventoryReq(
                orderId, List.of(new ReserveInventoryReq.OrderItem(uniqueId(), variantId, 1)))));
        assertEquals(InventoryErrorCode.DUPLICATE_INVENTORY_RESERVATION, error.getErrorCode());
        assertEquals(1, readInventory(variantId)[1]);
    }

    @Test
    @DisplayName("기존 반복 읽기 스냅샷이 있어도 다른 주문의 최신 예약을 반영한다")
    void existing_repeatable_read_snapshot_observes_committed_reservations() throws Exception {
        // given
        Long variantId = createOrderableVariantWithInventory(6);
        TransactionTemplate outer = new TransactionTemplate(transactionManager);
        outer.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        try (var executor = Executors.newSingleThreadExecutor()) {
            // when
            var response = outer.execute(status -> {
                jdbcTemplate.queryForObject("select count(*) from product", Long.class);
                try {
                    var first = executor.submit(() -> api.execute(new ReserveInventoryReq(uniqueId(),
                            List.of(new ReserveInventoryReq.OrderItem(uniqueId(), variantId, 4)))));
                    assertTrue(first.get(30, TimeUnit.SECONDS).reserved());
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
                return api.execute(new ReserveInventoryReq(uniqueId(),
                        List.of(new ReserveInventoryReq.OrderItem(uniqueId(), variantId, 4))));
            });

            // then
            assertFalse(response.reserved());
            assertEquals(2, response.shortages().getFirst().availableQuantity());
        }
        assertEquals(4, readInventory(variantId)[1]);
    }

    @Test
    @DisplayName("동시에 예약해도 총 재고보다 많은 수량이 예약되지 않는다")
    void concurrent_orders_cannot_reserve_more_than_available_inventory() throws Exception {
        // given
        Long variantId = createOrderableVariantWithInventory(6);
        CountDownLatch start = new CountDownLatch(1);
        AtomicReference<Throwable> firstFailure = new AtomicReference<>();
        AtomicReference<Throwable> secondFailure = new AtomicReference<>();
        List<Boolean> results = new ArrayList<>();

        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<?> firstRequest = executor.submit(() -> reserveAfter(start, variantId, firstFailure, results));
            Future<?> secondRequest = executor.submit(() -> reserveAfter(start, variantId, secondFailure, results));
            start.countDown();
            firstRequest.get(30, TimeUnit.SECONDS);
            secondRequest.get(30, TimeUnit.SECONDS);
        }

        // when
        int[] savedInventory = readInventory(variantId);

        // then
        assertNull(firstFailure.get());
        assertNull(secondFailure.get());
        assertEquals(1, results.stream().filter(Boolean::booleanValue).count());
        assertEquals(1, results.stream().filter(result -> !result).count());
        assertEquals(6, savedInventory[0]);
        assertEquals(4, savedInventory[1]);
    }

    private void reserveAfter(
            final CountDownLatch start,
            final Long variantId,
            final AtomicReference<Throwable> failure,
            final List<Boolean> results
    ) {
        try {
            if (!start.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("동시 예약 시작 신호 대기 시간이 초과되었습니다.");
            }
            var response = api.execute(new ReserveInventoryReq(uniqueId(),
                    List.of(new ReserveInventoryReq.OrderItem(uniqueId(), variantId, 4))));
            synchronized (results) {
                results.add(response.reserved());
            }
        } catch (Throwable throwable) {
            failure.set(throwable);
        }
    }

    private Long createOrderableVariantWithInventory(final int totalQuantity) {
        return new TransactionTemplate(transactionManager).execute(status -> {
            Product product = Product.of(1L, uniqueName(), null);
            var variant = product.addVariant(10000, List.of());

            productRepository.saveAndFlush(product);
            Inventory preparedInventory = Inventory.of(variant.getId(), totalQuantity);
            preparedInventory.resume();
            inventoryRepository.saveAndFlush(preparedInventory);
            return variant.getId();
        });
    }

    private Long createStoppedVariantWithInventory(final int totalQuantity) {
        return new TransactionTemplate(transactionManager).execute(status -> {
            Product product = Product.of(1L, uniqueName(), null);
            var variant = product.addVariant(10000, List.of());
            productRepository.saveAndFlush(product);
            Inventory preparedInventory = Inventory.of(variant.getId(), totalQuantity);
            preparedInventory.resume();
            inventoryRepository.saveAndFlush(preparedInventory);
            return variant.getId();
        });
    }

    private int[] readInventory(final Long variantId) {
        return new TransactionTemplate(transactionManager).execute(status -> {
            Inventory inventory = inventoryRepository.findByVariantId(variantId).orElseThrow();
            return new int[] {
                    inventory.getTotalQuantity(), inventory.getReservedQuantity(), inventory.getReservations().size()};
        });
    }

    private boolean hasCauseMessage(final Throwable error, final String expectedMessage) {
        Throwable cause = error;
        while (cause != null) {
            if (cause.getMessage() != null && cause.getMessage().contains(expectedMessage)) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private String uniqueName() {
        return UUID.randomUUID().toString().substring(0, 12);
    }

    private long uniqueId() {
        return (UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE) + 1;
    }
}
