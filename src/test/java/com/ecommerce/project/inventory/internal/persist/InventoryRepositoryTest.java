package com.ecommerce.project.inventory.internal.persist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.support.MySqlDataJpaTest;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.hibernate.Hibernate;
import java.util.List;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.testcontainers.containers.MySQLContainer;

@MySqlDataJpaTest
class InventoryRepositoryTest {

    @Autowired
    private InventoryRepository inventoryRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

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
        assertEquals(InventoryStatus.CLOSED, foundInventory.getStatus());
    }

    @Test
    @DisplayName("같은 Variant의 Inventory를 두 번 저장할 수 없다")
    void variant_id_is_unique() {
        // given
        Inventory preparedInventory = Inventory.of(2L, 10);
        preparedInventory.resume();
        inventoryRepository.saveAndFlush(preparedInventory);

        // when & then
        assertThrows(DataIntegrityViolationException.class,
                () -> inventoryRepository.saveAndFlush(Inventory.of(2L, 20)));
    }

    @Test
    @DisplayName("같은 주문의 같은 Inventory는 주문상품 ID가 달라도 저장할 수 없다")
    void reservation_order_id_is_unique_per_inventory() {
        // given
        Inventory inventory = Inventory.of(22L, 10);
        inventory.resume();
        inventory.reserve(220L, 221L, 1);
        Inventory savedInventory = inventoryRepository.saveAndFlush(inventory);

        // when & then
        assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(
                "insert into inventory_reservation (inventory_id, order_id, order_item_id, quantity, "
                        + "inventory_reservation_status) values (?, ?, ?, ?, ?)",
                savedInventory.getId(), 220L, 222L, 1, "RESERVED"));
    }

    @Test
    @DisplayName("기존 중복 예약이 있으면 V7 적용에 실패하고 데이터와 기존 제약을 보존한다")
    void reservation_unique_migration_fails_without_data_loss_when_duplicates_exist() throws Exception {
        // given
        try (MySQLContainer<?> legacyDatabase = new MySQLContainer<>("mysql:8.4")
                .withDatabaseName("inventory_migration_test")
                .withUsername("test")
                .withPassword("test")) {
            legacyDatabase.start();
            Flyway.configure()
                    .dataSource(legacyDatabase.getJdbcUrl(), legacyDatabase.getUsername(), legacyDatabase.getPassword())
                    .locations("classpath:db/migration")
                    .target("6")
                    .load()
                    .migrate();

            try (Connection connection = DriverManager.getConnection(
                    legacyDatabase.getJdbcUrl(), legacyDatabase.getUsername(), legacyDatabase.getPassword());
                    Statement statement = connection.createStatement()) {
                statement.executeUpdate("insert into inventory (inventory_id, variant_id, total_quantity, "
                        + "inventory_status) values (1, 50, 10, 'ACTIVE')");
                statement.executeUpdate("insert into inventory_reservation (inventory_reservation_id, inventory_id, "
                        + "order_id, order_item_id, quantity, inventory_reservation_status) values "
                        + "(1, 1, 500, 501, 1, 'RESERVED'), (2, 1, 500, 502, 1, 'RESERVED')");
            }

            // when
            assertThrows(FlywayException.class, () -> Flyway.configure()
                    .dataSource(legacyDatabase.getJdbcUrl(), legacyDatabase.getUsername(), legacyDatabase.getPassword())
                    .locations("classpath:db/migration")
                    .load()
                    .migrate());

            // then
            try (Connection connection = DriverManager.getConnection(
                    legacyDatabase.getJdbcUrl(), legacyDatabase.getUsername(), legacyDatabase.getPassword());
                    Statement statement = connection.createStatement()) {
                try (ResultSet rows = statement.executeQuery("select count(*) from inventory_reservation")) {
                    assertTrue(rows.next());
                    assertEquals(2, rows.getInt(1));
                }
                try (ResultSet oldIndex = statement.executeQuery("select count(*) from information_schema.statistics "
                        + "where table_schema = database() and table_name = 'inventory_reservation' "
                        + "and index_name = 'uk_inventory_reservation_order_item'")) {
                    assertTrue(oldIndex.next());
                    assertTrue(oldIndex.getInt(1) > 0);
                }
            }
        }
    }

    @Test
    @DisplayName("잠금 조회는 예약 컬렉션을 함께 초기화한다")
    void lock_query_initializes_reservations() {
        // given
        Inventory inventory = inventoryRepository.save(Inventory.of(31L, 10));
        inventory.resume();
        inventory.reserve(301L, 3011L, 3);
        entityManager.flush();
        entityManager.clear();

        // when
        Inventory locked = inventoryRepository.findAllByVariantIdInForUpdateOrderById(List.of(31L)).getFirst();

        // then
        assertTrue(Hibernate.isInitialized(locked.getReservations()));
        assertEquals(3, locked.getReservedQuantity());
    }

    @Test
    @DisplayName("잠금 조회는 초기화된 예약과 미커밋 변경을 보존한다")
    void lock_query_preserves_initialized_collection_and_uncommitted_changes() {
        // given
        Inventory inventory = inventoryRepository.save(Inventory.of(32L, 10));
        inventory.resume();
        inventory.reserve(302L, 3021L, 2);
        entityManager.flush();
        entityManager.clear();
        Inventory managed = inventoryRepository.findByVariantId(32L).orElseThrow();
        assertEquals(2, managed.getReservedQuantity());
        managed.reserve(303L, 3031L, 3);
        managed.changeTotalQuantity(12);

        // when
        Inventory locked = inventoryRepository.findAllByVariantIdInForUpdateOrderById(List.of(32L)).getFirst();

        // then
        // An unlocked snapshot may be replaced; pending aggregate changes must survive it.
        assertEquals(managed.getId(), locked.getId());
        assertTrue(entityManager.contains(locked));
        assertEquals(12, locked.getTotalQuantity());
        assertEquals(5, locked.getReservedQuantity());
        assertEquals(2, locked.getReservations().size());
        locked.changeTotalQuantity(13);
        entityManager.flush();
        entityManager.clear();
        Inventory reloaded = inventoryRepository.findByVariantId(32L).orElseThrow();
        assertEquals(13, reloaded.getTotalQuantity());
        assertEquals(5, reloaded.getReservedQuantity());
    }

    @Test
    @DisplayName("주문 기준 잠금 조회는 해당 재고를 오름차순으로 조회하고 다른 주문의 예약도 함께 읽는다")
    void order_lock_query_loads_all_reservations_in_inventory_order() {
        // given
        Inventory firstInventory = Inventory.of(33L, 10);
        firstInventory.resume();
        firstInventory.reserve(330L, 3301L, 2);
        firstInventory.reserve(331L, 3311L, 3);
        inventoryRepository.saveAndFlush(firstInventory);
        Inventory secondInventory = Inventory.of(34L, 10);
        secondInventory.resume();
        secondInventory.reserve(330L, 3302L, 1);
        inventoryRepository.saveAndFlush(secondInventory);
        inventoryRepository.saveAndFlush(Inventory.of(35L, 10));
        entityManager.clear();

        // when
        List<Inventory> inventories = inventoryRepository.findAllByOrderIdForUpdateOrderById(330L);

        // then
        assertEquals(List.of(firstInventory.getId(), secondInventory.getId()),
                inventories.stream().map(Inventory::getId).toList());
        assertEquals(5, inventories.getFirst().getReservedQuantity());
        assertEquals(2, inventories.getFirst().getReservations().size());
        inventories.forEach(inventory -> {
            assertTrue(Hibernate.isInitialized(inventory.getReservations()));
            assertEquals(LockModeType.PESSIMISTIC_WRITE, entityManager.getLockMode(inventory));
        });
    }

    @Test
    @DisplayName("이미 잠근 재고를 다시 조회해도 미커밋 변경을 보존하고 변경 추적을 유지한다")
    void repeated_lock_query_preserves_managed_inventory_changes() {
        // given
        inventoryRepository.saveAndFlush(Inventory.of(36L, 10));
        entityManager.clear();
        Inventory locked = inventoryRepository.findByVariantIdForUpdate(36L).orElseThrow();
        locked.resume();
        locked.reserve(360L, 3601L, 2);
        locked.changeTotalQuantity(12);

        // when
        Inventory reloaded = inventoryRepository.findAllByVariantIdInForUpdateOrderById(
                List.of(36L, 36L)).getFirst();

        // then
        assertEquals(locked.getId(), reloaded.getId());
        assertTrue(entityManager.contains(reloaded));
        assertEquals(LockModeType.PESSIMISTIC_WRITE, entityManager.getLockMode(reloaded));
        assertEquals(12, reloaded.getTotalQuantity());
        assertEquals(2, reloaded.getReservedQuantity());
        entityManager.flush();
        entityManager.clear();
        Inventory stored = inventoryRepository.findByVariantId(36L).orElseThrow();
        assertEquals(12, stored.getTotalQuantity());
        assertEquals(2, stored.getReservedQuantity());
    }

    @Test
    @DisplayName("여러 Variant의 Inventory를 ID 오름차순으로 잠근다")
    void locks_inventories_in_id_order() {
        // given
        Inventory firstInventory = inventoryRepository.saveAndFlush(Inventory.of(23L, 10));
        firstInventory.resume();
        Inventory secondInventory = inventoryRepository.saveAndFlush(Inventory.of(24L, 10));
        secondInventory.resume();

        // when
        List<Inventory> inventories = inventoryRepository.findAllByVariantIdInForUpdateOrderById(
                List.of(24L, 23L));

        // then
        assertEquals(List.of(firstInventory.getId(), secondInventory.getId()),
                inventories.stream().map(Inventory::getId).toList());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("예약과 수량 변경이 같은 Inventory 행을 잠가 예약량 미만 변경을 막는다")
    void concurrent_reservation_prevents_total_quantity_below_reservations() throws Exception {
        // given
        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> {
                    Inventory preparedInventory = Inventory.of(3L, 10);
                    preparedInventory.resume();
                    inventoryRepository.saveAndFlush(preparedInventory);
                });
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

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("동시에 예약해도 예약 수량이 총 재고를 넘지 않는다")
    void concurrent_reservations_do_not_exceed_total_quantity() throws Exception {
        // given
        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> {
                    Inventory preparedInventory = Inventory.of(4L, 6);
                    preparedInventory.resume();
                    inventoryRepository.saveAndFlush(preparedInventory);
                });
        CountDownLatch firstReservationSaved = new CountDownLatch(1);
        CountDownLatch commitFirstReservation = new CountDownLatch(1);
        AtomicReference<Throwable> secondReservationFailure = new AtomicReference<>();

        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<?> firstReservation = executor.submit(() -> new TransactionTemplate(transactionManager)
                    .executeWithoutResult(status -> {
                        Inventory inventory = inventoryRepository.findAllByVariantIdInForUpdateOrderById(
                                List.of(4L)).getFirst();
                        inventory.reserve(40L, 400L, 4);
                        inventoryRepository.saveAndFlush(inventory);
                        firstReservationSaved.countDown();
                        await(commitFirstReservation);
                    }));

            assertTrue(firstReservationSaved.await(10, TimeUnit.SECONDS));
            Future<?> secondReservation = executor.submit(() -> {
                try {
                    new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                        Inventory inventory = inventoryRepository.findAllByVariantIdInForUpdateOrderById(
                                List.of(4L)).getFirst();
                        inventory.reserve(41L, 410L, 4);
                        inventoryRepository.saveAndFlush(inventory);
                    });
                } catch (Throwable throwable) {
                    secondReservationFailure.set(throwable);
                }
            });

            try {
                assertThrows(TimeoutException.class, () -> secondReservation.get(500, TimeUnit.MILLISECONDS));
            } finally {
                commitFirstReservation.countDown();
            }
            firstReservation.get(10, TimeUnit.SECONDS);
            secondReservation.get(10, TimeUnit.SECONDS);
        } finally {
            commitFirstReservation.countDown();
        }

        // when
        int[] savedInventory = new TransactionTemplate(transactionManager).execute(status -> {
            Inventory inventory = inventoryRepository.findAllByVariantIdInForUpdateOrderById(List.of(4L)).getFirst();
            return new int[] {inventory.getTotalQuantity(), inventory.getReservedQuantity()};
        });

        // then
        assertNotNull(secondReservationFailure.get());
        assertTrue(secondReservationFailure.get() instanceof IllegalStateException);
        assertEquals(6, savedInventory[0]);
        assertEquals(4, savedInventory[1]);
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
