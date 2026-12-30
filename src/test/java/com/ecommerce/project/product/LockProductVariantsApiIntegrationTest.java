package com.ecommerce.project.product;

import com.ecommerce.project.product.api.LockProductVariantsApi;
import com.ecommerce.project.product.api.request.LockProductVariantsReq;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import java.util.List;
import java.util.concurrent.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.*;

@org.springframework.test.context.TestPropertySource(properties =
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.ecommerce.project.product.LockProductVariantsApiIntegrationTest$LockSqlInspector")
@MySqlSpringBootTest
class LockProductVariantsApiIntegrationTest {
    @Autowired ProductRepository products;
    @Autowired LockProductVariantsApi api;
    @Autowired PlatformTransactionManager manager;
    @Autowired JdbcTemplate jdbc;
    @Autowired javax.sql.DataSource dataSource;

    @Test
    @DisplayName("잠금 API 반환 뒤에도 호출자 커밋까지 다른 상품 변경이 대기하고 최신 삭제 상태를 읽는다")
    void holdsLockUntilCallerCommits() throws Exception {
        // given
        var tx = new TransactionTemplate(manager);
        Long variantId = tx.execute(s -> {
            var p = Product.of(1L, "잠금상품", null);
            var v = p.addVariant(100, List.of());
            products.saveAndFlush(p);
            return v.getId();
        });
        var held = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var connectionId = new CompletableFuture<Long>();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?> first = executor.submit(() -> tx.executeWithoutResult(s -> {
                var snapshot = api.execute(new LockProductVariantsReq(List.of(variantId, variantId)));
                assertThat(snapshot.variants()).hasSize(1);
                var product = products.findForChange(snapshot.variants().getFirst().productId()).orElseThrow();
                product.delete();
                products.flush();
                held.countDown();
                try { assertThat(release.await(15, TimeUnit.SECONDS)).isTrue(); }
                catch (InterruptedException e) { throw new AssertionError(e); }
            }));
            assertThat(held.await(10, TimeUnit.SECONDS)).isTrue();
            Future<Boolean> second = executor.submit(() -> tx.execute(s -> {
                connectionId.complete(jdbc.queryForObject("SELECT CONNECTION_ID()", Long.class));
                return api.execute(new LockProductVariantsReq(List.of(variantId))).variants().getFirst().productDeleted();
            }));
            try {
                // when
                long id = connectionId.get(10, TimeUnit.SECONDS);
                String url;
                try (var c = dataSource.getConnection()) { url = c.getMetaData().getURL(); }
                try (var observer = java.sql.DriverManager.getConnection(url, "root", "test");
                     var statement = observer.prepareStatement("SELECT COUNT(*) FROM information_schema.innodb_trx WHERE trx_mysql_thread_id=? AND trx_state='LOCK WAIT'")) {
                    statement.setLong(1, id);
                    boolean waiting = false;
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                    while (System.nanoTime() < deadline && !second.isDone()) {
                        try (var rows = statement.executeQuery()) {
                            rows.next();
                            if (rows.getInt(1) == 1) { waiting = true; break; }
                        }
                    }
                    assertThat(waiting).as("MySQL Product 루트 행 잠금 대기").isTrue();
                    assertThat(second.isDone()).isFalse();
                }
            } finally { release.countDown(); }
            // then
            first.get(10, TimeUnit.SECONDS);
            assertThat(second.get(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    @DisplayName("서로 다른 상품을 역순 요청해도 낮은 루트부터 잠그고 대기 후 최신 삭제 상태를 읽는다")
    void serializesOppositeProductRequestsInAscendingRootOrder() throws Exception {
        // given
        var tx = new TransactionTemplate(manager);
        long[] ids = tx.execute(s -> {
            var low = Product.of(1L, "첫번째상품", null);
            var lowVariant = low.addVariant(100, List.of());
            products.saveAndFlush(low);
            var high = Product.of(1L, "두번째상품", null);
            var highVariant = high.addVariant(200, List.of());
            products.saveAndFlush(high);
            return new long[] {low.getId(), high.getId(), lowVariant.getId(), highVariant.getId()};
        });
        assertThat(ids[0]).isLessThan(ids[1]);
        var firstProbe = new LockProbe();
        var secondProbe = new LockProbe();
        var firstConnection = new CompletableFuture<Long>();
        var secondConnection = new CompletableFuture<Long>();
        var allHeld = new CountDownLatch(1);
        var commit = new CountDownLatch(1);
        String url;
        try (var connection = dataSource.getConnection()) { url = connection.getMetaData().getURL(); }
        try (var connection = java.sql.DriverManager.getConnection(url, "root", "test");
             var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var observer = new JdbcTemplate(new org.springframework.jdbc.datasource.SingleConnectionDataSource(connection, true));
            Future<?> first = executor.submit(() -> {
                LockSqlInspector.probe.set(firstProbe);
                try {
                    tx.executeWithoutResult(s -> {
                        firstConnection.complete(jdbc.queryForObject("SELECT CONNECTION_ID()", Long.class));
                        api.execute(new LockProductVariantsReq(List.of(ids[3], ids[2], ids[3])));
                        products.findForChange(ids[0]).orElseThrow().delete();
                        products.findForChange(ids[1]).orElseThrow().delete();
                        products.flush();
                        allHeld.countDown();
                        awaitLatch(commit);
                    });
                } finally { LockSqlInspector.probe.remove(); }
            });
            try {
                awaitLatch(firstProbe.beforeSecondLock);
                long firstId = firstConnection.get(10, TimeUnit.SECONDS);
                // The inspector only pauses SQL submission. Actual acquired records come from InnoDB.
                org.awaitility.Awaitility.await().atMost(5, TimeUnit.SECONDS).untilAsserted(
                        () -> assertRootLocks(observer, firstId, List.of(ids[0])));
                Future<com.ecommerce.project.product.api.response.LockProductVariantsRes> second = executor.submit(() -> {
                    LockSqlInspector.probe.set(secondProbe);
                    try {
                        return tx.execute(s -> {
                            secondConnection.complete(jdbc.queryForObject("SELECT CONNECTION_ID()", Long.class));
                            return api.execute(new LockProductVariantsReq(List.of(ids[2], ids[3])));
                        });
                    } finally { LockSqlInspector.probe.remove(); }
                });
                long secondId = secondConnection.get(10, TimeUnit.SECONDS);

                // when
                String waitSql = """
                        SELECT r.LOCK_DATA AS requested_id, b.LOCK_DATA AS blocking_id,
                               r.INDEX_NAME, r.LOCK_MODE, r.LOCK_STATUS
                        FROM performance_schema.data_lock_waits w
                        JOIN performance_schema.data_locks r ON r.ENGINE_LOCK_ID=w.REQUESTING_ENGINE_LOCK_ID
                        JOIN performance_schema.data_locks b ON b.ENGINE_LOCK_ID=w.BLOCKING_ENGINE_LOCK_ID
                        JOIN performance_schema.threads rt ON rt.THREAD_ID=r.THREAD_ID
                        JOIN performance_schema.threads bt ON bt.THREAD_ID=b.THREAD_ID
                        WHERE rt.PROCESSLIST_ID=? AND bt.PROCESSLIST_ID=?
                          AND r.OBJECT_NAME='product' AND r.LOCK_TYPE='RECORD'
                        """;
                org.awaitility.Awaitility.await().atMost(10, TimeUnit.SECONDS).untilAsserted(() -> {
                    var waits = observer.queryForList(waitSql, secondId, firstId);
                    assertThat(waits).hasSize(1);
                    assertThat(waits.getFirst()).containsEntry("requested_id", Long.toString(ids[0]))
                            .containsEntry("blocking_id", Long.toString(ids[0]))
                            .containsEntry("INDEX_NAME", "PRIMARY").containsEntry("LOCK_STATUS", "WAITING");
                    assertThat(waits.getFirst().get("LOCK_MODE").toString()).startsWith("X");
                    System.out.println("Product wait graph: " + waits);
                });
                assertThat(second.isDone()).isFalse();
                firstProbe.continueSecondLock.countDown();
                awaitLatch(allHeld);
                assertRootLocks(observer, firstId, List.of(ids[0], ids[1]));
                assertThat(second.isDone()).isFalse();
                commit.countDown();
                first.get(10, TimeUnit.SECONDS);
                awaitLatch(secondProbe.beforeSecondLock);
                org.awaitility.Awaitility.await().atMost(5, TimeUnit.SECONDS).untilAsserted(
                        () -> assertRootLocks(observer, secondId, List.of(ids[0])));
                secondProbe.continueSecondLock.countDown();

                // then
                var result = second.get(10, TimeUnit.SECONDS);
                assertThat(result.variants()).extracting(v -> v.productId()).containsExactly(ids[0], ids[1]);
                assertThat(result.variants()).allSatisfy(v -> {
                    assertThat(v.productDeleted()).isTrue();
                    assertThat(v.variantDeleted()).isFalse();
                });
                assertThat(result.variants()).extracting(v -> v.unitPrice()).containsExactly(100, 200);
                assertThat(jdbc.queryForList("SELECT product_status FROM product WHERE product_id IN (?, ?) ORDER BY product_id",
                        String.class, ids[0], ids[1])).containsExactly("DELETED", "DELETED");
                assertThat(observer.queryForObject("SELECT COUNT(*) FROM performance_schema.data_lock_waits w "
                        + "JOIN performance_schema.threads t ON t.THREAD_ID=w.REQUESTING_THREAD_ID "
                        + "WHERE t.PROCESSLIST_ID IN (?, ?)", Integer.class, firstId, secondId)).isZero();
                for (var probe : List.of(firstProbe, secondProbe)) {
                    assertThat(probe.sql).hasSize(2);
                    for (int i = 0; i < 2; i++) {
                        String sql = probe.sql.get(i);
                        assertThat(sql.toLowerCase()).contains("for update").doesNotContain(" join ");
                        assertThat(sql.chars().filter(c -> c == '?').count()).isEqualTo(1);
                        var plan = observer.queryForList("EXPLAIN " + sql, ids[i]);
                        assertThat(plan).hasSize(1);
                        assertThat(plan.getFirst()).containsEntry("table", "product")
                                .containsEntry("key", "PRIMARY").containsEntry("type", "const");
                        System.out.println("Product root SQL [id=" + ids[i] + "]: " + sql + "; EXPLAIN=" + plan);
                    }
                }
            } finally {
                firstProbe.continueSecondLock.countDown();
                secondProbe.continueSecondLock.countDown();
                commit.countDown();
            }
        }
    }

    private static void assertRootLocks(JdbcTemplate observer, long connectionId, List<Long> expected) {
        var locks = observer.queryForList("""
                SELECT CAST(l.LOCK_DATA AS UNSIGNED) FROM performance_schema.data_locks l
                JOIN information_schema.innodb_trx t ON t.trx_id=l.ENGINE_TRANSACTION_ID
                WHERE t.trx_mysql_thread_id=? AND l.OBJECT_NAME='product' AND l.INDEX_NAME='PRIMARY'
                  AND l.LOCK_TYPE='RECORD' AND l.LOCK_STATUS='GRANTED' AND l.LOCK_MODE LIKE 'X%'
                ORDER BY CAST(l.LOCK_DATA AS UNSIGNED)
                """, Long.class, connectionId);
        assertThat(locks).containsExactlyElementsOf(expected);
        System.out.println("Product granted roots [connection=" + connectionId + "]: " + locks);
    }

    private static void awaitLatch(CountDownLatch latch) {
        try { assertThat(latch.await(20, TimeUnit.SECONDS)).isTrue(); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new AssertionError(e); }
    }

    private static final class LockProbe {
        final List<String> sql = new java.util.ArrayList<>();
        final CountDownLatch beforeSecondLock = new CountDownLatch(1);
        final CountDownLatch continueSecondLock = new CountDownLatch(1);
    }

    public static class LockSqlInspector implements org.hibernate.resource.jdbc.spi.StatementInspector {
        static final ThreadLocal<LockProbe> probe = new ThreadLocal<>();

        @Override
        public String inspect(String sql) {
            var current = probe.get();
            if (current != null && sql.toLowerCase().contains("for update")
                    && sql.toLowerCase().startsWith("select product_id from product ")) {
                System.out.println("Captured root SQL: " + sql);
                current.sql.add(sql);
                if (current.sql.size() == 2) {
                    current.beforeSecondLock.countDown();
                    awaitLatch(current.continueSecondLock);
                }
            }
            return sql;
        }
    }

}
