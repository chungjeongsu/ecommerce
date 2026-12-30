package com.ecommerce.project.inventory;

import com.ecommerce.project.inventory.api.ReserveInventoryApi;
import com.ecommerce.project.inventory.api.request.ReserveInventoryReq;
import com.ecommerce.project.inventory.internal.application.command.CloseInventoryCommand;
import com.ecommerce.project.inventory.internal.application.usecase.CloseInventoryUseCase;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.persist.UserRepository;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.*;

@MySqlSpringBootTest
class InventorySalesConcurrencyIntegrationTest {
    @Autowired com.ecommerce.project.order.internal.application.usecase.CreateOrderUseCase createOrder;
    @Autowired InventoryRepository inventories;
    @Autowired ProductRepository products;
    @Autowired UserRepository users;
    @Autowired ReserveInventoryApi reserve;
    @Autowired CloseInventoryUseCase close;
    @Autowired PlatformTransactionManager manager;
    @Autowired JdbcTemplate jdbc;
    @Autowired javax.sql.DataSource dataSource;

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    @DisplayName("중지와 예약 양쪽 선행 순서에서 실제 Inventory 잠금 대기와 최종 상태를 확인한다")
    void stopAndReserve(boolean stopFirst) throws Exception {
        // given
        var tx = new TransactionTemplate(manager);
        long[] ids = tx.execute(s -> {
            var seller = users.saveAndFlush(User.of("seller", UUID.randomUUID()+"@example.com",
                    "$2a$10$"+"a".repeat(53), UserRole.SELLER));
            var product = Product.of(seller.getId(), "Item", null);
            var variant = product.addVariant(100, List.of());
            products.saveAndFlush(product);
            var inventory = inventories.saveAndFlush(Inventory.of(variant.getId(), 10, InventoryStatus.ACTIVE));
            return new long[]{seller.getId(), variant.getId(), inventory.getId()};
        });
        var held = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var connection = new CompletableFuture<Long>();
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = pool.submit(() -> tx.executeWithoutResult(s -> {
                if (stopFirst) close.execute(new CloseInventoryCommand(ids[0], ids[1]));
                else reserve.execute(new ReserveInventoryReq(100L, List.of(new ReserveInventoryReq.OrderItem(101L, ids[1], 7))));
                held.countDown();
                try { assertThat(release.await(20, TimeUnit.SECONDS)).isTrue(); }
                catch (InterruptedException e) { throw new AssertionError(e); }
            }));
            assertThat(held.await(10, TimeUnit.SECONDS)).isTrue();
            // when
            var second = pool.submit(() -> tx.execute(s -> {
                connection.complete(jdbc.queryForObject("select connection_id()", Long.class));
                if (stopFirst) return reserve.execute(new ReserveInventoryReq(200L,
                        List.of(new ReserveInventoryReq.OrderItem(201L, ids[1], 7))));
                return close.execute(new CloseInventoryCommand(ids[0], ids[1]));
            }));
            try {
                long id = connection.get(10, TimeUnit.SECONDS);
                String url;
                try (var c = dataSource.getConnection()) { url = c.getMetaData().getURL(); }
                try (var observer = java.sql.DriverManager.getConnection(url, "root", "test");
                     var stmt = observer.prepareStatement("SELECT l.OBJECT_NAME, l.INDEX_NAME, l.LOCK_DATA, t.PROCESSLIST_INFO FROM performance_schema.data_lock_waits w JOIN performance_schema.data_locks l ON l.ENGINE_LOCK_ID=w.REQUESTING_ENGINE_LOCK_ID JOIN performance_schema.threads t ON t.THREAD_ID=w.REQUESTING_THREAD_ID WHERE t.PROCESSLIST_ID=?")) {
                    stmt.setLong(1, id);
                    boolean waiting = false;
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                    while (System.nanoTime() < deadline && !second.isDone()) {
                        try (var rows = stmt.executeQuery()) {
                            if (rows.next()) {
                                assertThat(rows.getString(1)).isEqualTo("inventory");
                                assertThat(rows.getString(2)).isEqualTo("PRIMARY");
                                System.out.println("Inventory wait: "+rows.getString(3)+" SQL: "+rows.getString(4));
                                waiting = true; break;
                            }
                        }
                    }
                    assertThat(waiting).isTrue();
                }
            } finally { release.countDown(); }
            // then
            first.get(10, TimeUnit.SECONDS);
            if (stopFirst) assertThatThrownBy(() -> second.get(10, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(com.ecommerce.project.global.exception.BusinessException.class);
            else second.get(10, TimeUnit.SECONDS);
            tx.executeWithoutResult(s -> {
                var result = inventories.findByVariantIdForUpdate(ids[1]).orElseThrow();
                assertThat(result.getStatus()).isEqualTo(stopFirst ? InventoryStatus.CLOSED : InventoryStatus.CLOSING);
                assertThat(result.getAllocatedQuantity()).isEqualTo(stopFirst ? 0 : 7);
            });
            System.out.println(jdbc.queryForList("EXPLAIN SELECT inventory_id FROM inventory WHERE inventory_id = "+ids[2]+" FOR UPDATE"));
        }
    }
    @org.junit.jupiter.api.Test
    @DisplayName("역순 재고 요청도 모든 루트를 오름차순 잠그며 이전 스냅샷 이후의 배정 수량을 읽는다")
    void reversedRootsReadLatestAllocation() throws Exception {
        // given
        inventories.saveAllAndFlush(List.of(Inventory.of(9001L, 10, InventoryStatus.ACTIVE),
                Inventory.of(9002L, 10, InventoryStatus.ACTIVE)));
        var tx = new TransactionTemplate(manager);
        tx.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_REPEATABLE_READ);
        var held = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var snapshot = new CountDownLatch(1);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = pool.submit(() -> tx.executeWithoutResult(s -> {
                var roots = inventories.findAllByVariantIdInForUpdateOrderById(List.of(9002L, 9001L));
                assertThat(roots).extracting(Inventory::getId).isSorted();
                roots.forEach(i -> i.reserve(500L, i.getVariantId(), 7));
                inventories.saveAllAndFlush(roots);
                held.countDown();
                try { assertThat(release.await(20, TimeUnit.SECONDS)).isTrue(); }
                catch (InterruptedException e) { throw new AssertionError(e); }
            }));
            assertThat(held.await(10, TimeUnit.SECONDS)).isTrue();
            // when
            var second = pool.submit(() -> tx.execute(s -> {
                jdbc.queryForObject("select count(*) from inventory_reservation", Long.class);
                inventories.findByVariantId(9001L).orElseThrow().getAvailableQuantity();
                snapshot.countDown();
                return inventories.findAllByVariantIdInForUpdateOrderById(List.of(9001L, 9002L))
                        .stream().map(Inventory::getAvailableQuantity).toList();
            }));
            try {
                assertThat(snapshot.await(10, TimeUnit.SECONDS)).isTrue();
                assertInventoryWait(second);
                assertThatThrownBy(() -> second.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
            } finally { release.countDown(); }
            // then
            first.get(10, TimeUnit.SECONDS);
            assertThat(second.get(10, TimeUnit.SECONDS)).containsExactly(3, 3);
        }
    }

    @org.junit.jupiter.api.Test
    @DisplayName("실제 주문의 기본 격리 수준과 선행 상품 조회에서도 잠금 대기 후 최신 배정량으로 과예약을 거절한다")
    void actualOrderReadsCommittedAllocationAfterWait() throws Exception {
        // given
        var tx = new TransactionTemplate(manager);
        long[] ids = tx.execute(s -> {
            var buyer = users.saveAndFlush(User.of("buyer", UUID.randomUUID()+"@example.com",
                    "$2a$10$"+"a".repeat(53), UserRole.BUYER));
            var seller = users.saveAndFlush(User.of("seller", UUID.randomUUID()+"@example.com",
                    "$2a$10$"+"a".repeat(53), UserRole.SELLER));
            var product = Product.of(seller.getId(), "Item", null);
            var variant = product.addVariant(100, List.of());
            products.saveAndFlush(product);
            inventories.saveAndFlush(Inventory.of(variant.getId(), 10, InventoryStatus.ACTIVE));
            return new long[]{buyer.getId(), variant.getId()};
        });
        var held = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var started = new CountDownLatch(1);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = pool.submit(() -> tx.executeWithoutResult(s -> {
                var root = inventories.findByVariantIdForUpdate(ids[1]).orElseThrow();
                root.reserve(90000L, 90000L, 7);
                inventories.saveAndFlush(root);
                held.countDown();
                try { assertThat(release.await(20, TimeUnit.SECONDS)).isTrue(); }
                catch (InterruptedException e) { throw new AssertionError(e); }
            }));
            assertThat(held.await(10, TimeUnit.SECONDS)).isTrue();
            // when
            var order = pool.submit(() -> {
                started.countDown();
                return createOrder.execute(new com.ecommerce.project.order.internal.application.command.CreateOrderCommand(
                        ids[0], List.of(new com.ecommerce.project.order.internal.application.command.CreateOrderCommand.Item(ids[1], 7, 100L))));
            });
            try {
                assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
                assertInventoryWait(order);
                assertThatThrownBy(() -> order.get(300, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
            } finally { release.countDown(); }
            // then
            first.get(10, TimeUnit.SECONDS);
            var result = order.get(10, TimeUnit.SECONDS);
            assertThat(result).isInstanceOf(com.ecommerce.project.order.internal.application.result.CreateOrderFailureResult.class);
            var failure = (com.ecommerce.project.order.internal.application.result.CreateOrderFailureResult) result;
            assertThat(failure.shortages().getFirst().availableQuantity()).isEqualTo(3);
            assertThat(jdbc.queryForObject("select count(*) from orders where buyer_id=?", Long.class, ids[0])).isZero();
            assertThat(jdbc.queryForObject("select sum(quantity) from inventory_reservation", Long.class)).isEqualTo(7);
        }
    }

    @Autowired jakarta.persistence.EntityManager em;

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("선조회와 상위 변경이 있어도 경쟁 커밋 후 최신 예약과 상태를 읽고 호출자 변경 추적 및 롤백을 보존한다")
    void dirtyCallerRefreshesInventory(boolean closing) throws Exception {
        // given
        var tx = new TransactionTemplate(manager);
        tx.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_REPEATABLE_READ);
        long[] ids = tx.execute(s -> {
            var product = products.saveAndFlush(Product.of(1L, "Before", null));
            var variant = product.addVariant(100, List.of());
            products.flush();
            var root = inventories.saveAndFlush(Inventory.of(variant.getId(), 10, InventoryStatus.ACTIVE));
            var now = java.time.LocalDateTime.now();
            var order = com.ecommerce.project.order.internal.domain.Order.of(UUID.randomUUID(), 1L,
                    List.of(com.ecommerce.project.order.internal.domain.OrderItem.of(variant.getId(), "Item", "", 100, 1)), now, now.plusHours(1));
            em.persist(order);
            var payment = com.ecommerce.project.payment.internal.domain.Payment.of(order.getId(), 100, UUID.randomUUID().toString(), UUID.randomUUID().toString(), now, now.plusHours(1));
            em.persist(payment);
            return new long[]{product.getId(), variant.getId(), root.getId(), order.getId(), payment.getId()};
        });
        for (boolean rollback : List.of(false, true)) {
            var snapshot = new CountDownLatch(1);
            var held = new CountDownLatch(1);
            var release = new CountDownLatch(1);
            try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
                var caller = pool.submit(() -> tx.executeWithoutResult(status -> {
                    var product = products.findForChange(ids[0]).orElseThrow();
                    var order = em.find(com.ecommerce.project.order.internal.domain.Order.class, ids[3]);
                    var payment = em.find(com.ecommerce.project.payment.internal.domain.Payment.class, ids[4]);
                    assertThat(inventories.findByVariantId(ids[1]).orElseThrow().getAvailableQuantity()).isEqualTo(10);
                    product.changeName("Pending");
                    order.cancel();
                    payment.startApproval("key");
                    snapshot.countDown();
                    await(held);
                    // when
                    var root = inventories.findByVariantIdForUpdate(ids[1]).orElseThrow();
                    // then
                    assertThat(root.getAllocatedQuantity()).isEqualTo(7);
                    assertThat(root.getStatus()).isEqualTo(closing ? InventoryStatus.CLOSING : InventoryStatus.ACTIVE);
                    assertThatThrownBy(() -> root.reserve(222L, 222L, 7)).isInstanceOf(RuntimeException.class);
                    assertThat(em.contains(product)).isTrue();
                    assertThat(em.contains(order)).isTrue();
                    assertThat(em.contains(payment)).isTrue();
                    if (!closing) root.changeTotalQuantity(11);
                    product.changeName("After");
                    payment.abort();
                    if (rollback) status.setRollbackOnly();
                }));
                await(snapshot);
                var competitor = pool.submit(() -> tx.executeWithoutResult(status -> {
                    var root = inventories.findByVariantIdForUpdate(ids[1]).orElseThrow();
                    root.reserve(111L, 111L, 7);
                    if (closing) root.startClosing();
                    inventories.flush();
                    held.countDown();
                    await(release);
                }));
                try { assertInventoryWait(caller); } finally { release.countDown(); }
                competitor.get(10, TimeUnit.SECONDS);
                caller.get(10, TimeUnit.SECONDS);
                assertThat(jdbc.queryForObject("select name from product where product_id=?", String.class, ids[0])).isEqualTo(rollback ? "Before" : "After");
                assertThat(jdbc.queryForObject("select order_status from orders where order_id=?", String.class, ids[3])).isEqualTo(rollback ? "ACCEPTED" : "CANCELLED");
                assertThat(jdbc.queryForObject("select payment_status from payment where payment_id=?", String.class, ids[4])).isEqualTo(rollback ? "READY" : "ABORTED");
                assertThat(jdbc.queryForObject("select total_quantity from inventory where inventory_id=?", Integer.class, ids[2])).isEqualTo(!closing && !rollback ? 11 : 10);
                jdbc.update("update inventory set total_quantity=10 where inventory_id=?", ids[2]);
                jdbc.update("delete from inventory_reservation where inventory_id=?", ids[2]);
                jdbc.update("update inventory set inventory_status='ACTIVE' where inventory_id=?", ids[2]);
                jdbc.update("update product set name='Before' where product_id=?", ids[0]);
                jdbc.update("update orders set order_status='ACCEPTED' where order_id=?", ids[3]);
                jdbc.update("update payment set payment_status='READY' where payment_id=?", ids[4]);
            }
        }
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"clean", "quantity", "reservation"})
    @DisplayName("미커밋 재고 변경이 있는 역순 예약 API도 모든 루트 잠금 후 쓰며 경쟁 예약과 변경을 보존한다")
    void reversedReservationApis(String dirty) throws Exception {
        // given
        var tx = new TransactionTemplate(manager);
        long[] ids = tx.execute(s -> {
            var product = Product.of(1L, "Item", null);
            var a = product.addVariant(100, List.of());
            products.saveAndFlush(product);
            var other = Product.of(1L, "Other", null);
            var b = other.addVariant(100, List.of());
            products.saveAndFlush(other);
            var first = inventories.saveAndFlush(Inventory.of(a.getId(), 10, InventoryStatus.ACTIVE));
            var second = inventories.saveAndFlush(Inventory.of(b.getId(), 10, InventoryStatus.ACTIVE));
            return new long[]{a.getId(), b.getId(), first.getId(), second.getId()};
        });
        String url;
        try (var c = dataSource.getConnection()) { url = c.getMetaData().getURL(); }
        try (var observer = java.sql.DriverManager.getConnection(url, "root", "test");
             var statement = observer.createStatement();
             var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            String oldOutput;
            boolean oldLogging;
            try (var settings = statement.executeQuery("select @@global.log_output, @@global.general_log")) {
                settings.next(); oldOutput = settings.getString(1); oldLogging = settings.getBoolean(2);
            }
            statement.execute("SET GLOBAL log_output='TABLE'");
            statement.execute("SET GLOBAL general_log=ON");
            var held = new CountDownLatch(1);
            var release = new CountDownLatch(1);
            var connections = new java.util.concurrent.CopyOnWriteArrayList<Long>();
            var start = jdbc.queryForObject("select current_timestamp(6)", java.sql.Timestamp.class);
            try {
                var first = pool.submit(() -> tx.execute(s -> {
                    connections.add(jdbc.queryForObject("select connection_id()", Long.class));
                    var result = reserve.execute(new ReserveInventoryReq(333L, List.of(
                            new ReserveInventoryReq.OrderItem(331L, ids[0], 7), new ReserveInventoryReq.OrderItem(332L, ids[1], 7))));
                    held.countDown();
                    await(release);
                    return result;
                }));
                await(held);
                // when
                var second = pool.submit(() -> tx.execute(s -> {
                    connections.add(jdbc.queryForObject("select connection_id()", Long.class));
                    var high = inventories.findByVariantId(ids[1]).orElseThrow();
                    if (dirty.equals("quantity")) high.changeTotalQuantity(12);
                    if (dirty.equals("reservation")) high.reserve(555L, 551L, 1);
                    return reserve.execute(new ReserveInventoryReq(444L, List.of(
                            new ReserveInventoryReq.OrderItem(441L, ids[1], 7), new ReserveInventoryReq.OrderItem(442L, ids[0], 7))));
                }));
                try {
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                    boolean waiting = false;
                    while (System.nanoTime() < deadline && !second.isDone()) {
                        try (var rows = statement.executeQuery("SELECT l.OBJECT_NAME,t.PROCESSLIST_ID,b.PROCESSLIST_ID,t.PROCESSLIST_INFO FROM performance_schema.data_lock_waits w JOIN performance_schema.data_locks l ON l.ENGINE_LOCK_ID=w.REQUESTING_ENGINE_LOCK_ID JOIN performance_schema.threads t ON t.THREAD_ID=w.REQUESTING_THREAD_ID JOIN performance_schema.threads b ON b.THREAD_ID=w.BLOCKING_THREAD_ID")) {
                            if (rows.next() && connections.size() == 2) {
                                assertThat(rows.getString(1)).isEqualTo("product");
                                assertThat(rows.getLong(2)).isEqualTo(connections.get(1));
                                assertThat(rows.getLong(3)).isEqualTo(connections.get(0));
                                System.out.println("Reverse API Product wait: " + rows.getString(4));
                                waiting = true; break;
                            }
                        }
                    }
                    assertThat(waiting).isTrue();
                } finally { release.countDown(); }
                // then
                assertThat(first.get(10, TimeUnit.SECONDS).reserved()).isTrue();
                var failed = second.get(10, TimeUnit.SECONDS);
                assertThat(failed.reserved()).isFalse();
                assertThat(failed.shortages()).extracting(x -> x.availableQuantity()).containsExactly(dirty.equals("quantity") ? 5 : dirty.equals("reservation") ? 2 : 3, 3);
                for (long connection : connections) {
                    try (var query = observer.prepareStatement("select argument from mysql.general_log where thread_id=? and event_time>=? and command_type in ('Query','Execute') and argument like 'select inventory_id from inventory where inventory_id = % for update' order by event_time")) {
                        query.setLong(1, connection); query.setTimestamp(2, start);
                        var sql = new java.util.ArrayList<String>();
                        try (var rows = query.executeQuery()) { while (rows.next()) sql.add(rows.getString(1)); }
                        assertThat(sql).containsExactly(
                                "select inventory_id from inventory where inventory_id = " + ids[2] + " for update",
                                "select inventory_id from inventory where inventory_id = " + ids[3] + " for update");
                        System.out.println("Reverse API connection " + connection + " root SQL: " + sql);
                    }
                    try (var query = observer.prepareStatement("select argument from mysql.general_log where thread_id=? and event_time>=? and command_type in ('Query','Execute') order by event_time")) {
                        query.setLong(1, connection); query.setTimestamp(2, start);
                        var sql = new java.util.ArrayList<String>();
                        try (var rows = query.executeQuery()) { while (rows.next()) sql.add(rows.getString(1)); }
                        int lastRoot = sql.indexOf("select inventory_id from inventory where inventory_id = " + ids[3] + " for update");
                        assertThat(lastRoot).isGreaterThanOrEqualTo(0);
                        assertThat(sql.subList(0, lastRoot)).noneMatch(q -> q.toLowerCase().startsWith("update inventory ")
                                || q.toLowerCase().startsWith("insert into inventory_reservation "));
                        System.out.println("Dirty API " + dirty + " connection " + connection + " SQL: " + sql);
                    }
                }
                assertThat(jdbc.queryForList("select sum(quantity) from inventory_reservation group by inventory_id", Long.class)).containsExactlyInAnyOrder(7L, dirty.equals("reservation") ? 8L : 7L);
                assertThat(jdbc.queryForObject("select total_quantity from inventory where inventory_id=?", Integer.class, ids[3]))
                        .isEqualTo(dirty.equals("quantity") ? 12 : 10);
                assertThat(jdbc.queryForObject("select count(*) from inventory_reservation where order_id=555", Long.class))
                        .isEqualTo(dirty.equals("reservation") ? 1 : 0);
                assertThat(jdbc.queryForObject("select count(*) from inventory_reservation where order_id=444", Long.class)).isZero();
            } finally { release.countDown(); statement.execute("SET GLOBAL general_log=" + (oldLogging ? "ON" : "OFF"));
                statement.execute("SET GLOBAL log_output='" + oldOutput + "'"); }
        }
    }

    private static void await(CountDownLatch latch) {
        try { assertThat(latch.await(20, TimeUnit.SECONDS)).isTrue(); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new AssertionError(e); }
    }

    private void assertInventoryWait(Future<?> request) throws Exception {
        String url;
        try (var c = dataSource.getConnection()) { url = c.getMetaData().getURL(); }
        try (var observer = java.sql.DriverManager.getConnection(url, "root", "test");
             var stmt = observer.createStatement()) {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (System.nanoTime() < deadline && !request.isDone()) {
                try (var rows = stmt.executeQuery("SELECT l.INDEX_NAME, l.LOCK_DATA, t.PROCESSLIST_INFO FROM performance_schema.data_lock_waits w JOIN performance_schema.data_locks l ON l.ENGINE_LOCK_ID=w.REQUESTING_ENGINE_LOCK_ID JOIN performance_schema.threads t ON t.THREAD_ID=w.REQUESTING_THREAD_ID WHERE l.OBJECT_NAME='inventory'")) {
                    if (rows.next()) {
                        assertThat(rows.getString(1)).isEqualTo("PRIMARY");
                        System.out.println("Inventory wait: "+rows.getString(2)+" SQL: "+rows.getString(3));
                        return;
                    }
                }
            }
            fail("Inventory 루트 잠금 대기가 관찰되어야 한다");
        }
    }

}
