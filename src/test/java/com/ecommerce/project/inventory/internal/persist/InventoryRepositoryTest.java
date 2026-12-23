package com.ecommerce.project.inventory.internal.persist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.support.MySqlDataJpaTest;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@MySqlDataJpaTest
class InventoryRepositoryTest {

    @Autowired
    private InventoryRepository inventoryRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    @DisplayName("Inventory를 저장하고 Variant ID로 조회할 수 있어야 한다")
    void inventory_can_be_saved_and_found_by_variant_id() {
        // given
        Inventory inventory = Inventory.of(1L, 10);

        // when
        Inventory savedInventory = inventoryRepository.save(inventory);
        Inventory foundInventory = inventoryRepository.findByVariantId(1L).orElseThrow();

        // then
        assertTrue(savedInventory.getId() != null);
        assertEquals(savedInventory.getId(), foundInventory.getId());
        assertEquals(1L, foundInventory.getVariantId());
        assertEquals(10, foundInventory.getTotalQuantity());
        assertEquals(InventoryStatus.ACTIVE, foundInventory.getStatus());
    }

    @Test
    @DisplayName("같은 Variant의 Inventory를 두 번 저장할 수 없다")
    void variant_id_is_unique() {
        // given
        inventoryRepository.saveAndFlush(Inventory.of(2L, 10));

        // when & then
        assertThrows(DataIntegrityViolationException.class,
                () -> inventoryRepository.saveAndFlush(Inventory.of(2L, 20)));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("예약과 수량 변경이 같은 Inventory 행을 잠가 예약량 미만 변경을 막는다")
    void concurrent_reservation_prevents_total_quantity_below_reservations() throws Exception {
        // given
        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> inventoryRepository.saveAndFlush(Inventory.of(3L, 10)));
        try {
            CountDownLatch reservationSaved = new CountDownLatch(1);
            CountDownLatch commitReservation = new CountDownLatch(1);
            CountDownLatch updateStarted = new CountDownLatch(1);
            AtomicReference<Throwable> updateFailure = new AtomicReference<>();

            try (var executor = Executors.newFixedThreadPool(2)) {
                Future<?> reserveFuture = executor.submit(() -> new TransactionTemplate(transactionManager)
                        .executeWithoutResult(status -> {
                            Inventory inventory = inventoryRepository.findByVariantIdForUpdate(3L).orElseThrow();
                            inventory.reserve(30L, 31L, 4);
                            inventoryRepository.saveAndFlush(inventory);
                            reservationSaved.countDown();
                            await(commitReservation);
                        }));

                assertTrue(reservationSaved.await(10, TimeUnit.SECONDS), "예약 트랜잭션이 재고 잠금을 획득해야 합니다.");
                Future<?> updateFuture = executor.submit(() -> {
                    updateStarted.countDown();
                    try {
                        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                            Inventory inventory = inventoryRepository.findByVariantIdForUpdate(3L).orElseThrow();
                            inventory.changeTotalQuantity(3);
                            inventoryRepository.saveAndFlush(inventory);
                        });
                    } catch (Throwable throwable) {
                        updateFailure.set(throwable);
                    }
                });

                try {
                    assertTrue(updateStarted.await(10, TimeUnit.SECONDS));
                    assertThrows(TimeoutException.class, () -> updateFuture.get(500, TimeUnit.MILLISECONDS));
                } finally {
                    commitReservation.countDown();
                }

                reserveFuture.get(10, TimeUnit.SECONDS);
                updateFuture.get(10, TimeUnit.SECONDS);
            }

            // when
            int[] storedInventory = new TransactionTemplate(transactionManager).execute(status -> {
                Inventory inventory = inventoryRepository.findByVariantIdForUpdate(3L).orElseThrow();
                return new int[] {inventory.getTotalQuantity(), inventory.getReservedQuantity()};
            });

            // then
            assertTrue(updateFailure.get() instanceof IllegalArgumentException);
            assertEquals(10, storedInventory[0]);
            assertEquals(4, storedInventory[1]);
        } finally {
            new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                    inventoryRepository.findByVariantId(3L).ifPresent(inventoryRepository::delete));
        }
    }

    private void await(final CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("예약 커밋 허용을 기다리는 시간이 초과되었습니다.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError("예약 트랜잭션이 중단되었습니다.", exception);
        }
    }
}
