package com.ecommerce.project.product;

import com.ecommerce.project.inventory.internal.application.command.*;
import com.ecommerce.project.inventory.internal.application.usecase.*;
import com.ecommerce.project.inventory.api.*;
import com.ecommerce.project.inventory.api.request.*;
import com.ecommerce.project.inventory.internal.domain.*;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.product.internal.application.command.*;
import com.ecommerce.project.product.internal.application.usecase.*;
import com.ecommerce.project.product.internal.domain.*;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.user.internal.domain.*;
import com.ecommerce.project.user.internal.persist.UserRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.*;

@MySqlSpringBootTest
class ProductDeletionConcurrencyIntegrationTest {
    @Autowired ProductRepository products;
    @Autowired UserRepository users;
    @Autowired InventoryRepository inventories;
    @Autowired DeleteProductUseCase deleteProduct;
    @Autowired DeleteVariantUseCase deleteVariant;
    @Autowired CreateInventoryUseCase create;
    @Autowired ResumeInventoryUseCase resume;
    @Autowired com.ecommerce.project.order.internal.application.usecase.CreateOrderUseCase order;
    @Autowired com.ecommerce.project.order.internal.persist.OrderRepository orders;
    @Autowired PlatformTransactionManager manager;
    @Autowired JdbcTemplate jdbc;
    @Autowired javax.sql.DataSource dataSource;

    @ParameterizedTest
    @CsvSource({"0,true,true", "0,false,true", "1,true,true", "1,false,true", "2,true,true", "2,false,true",
                "0,true,false", "0,false,false", "1,true,false", "1,false,false", "2,true,false", "2,false,false"})
    @DisplayName("실제 삭제와 생성·재개·예약은 양쪽 선행 순서에서 MySQL 루트 잠금으로 직렬화된다")
    void serializesDeletion(int action, boolean wholeProduct, boolean deletionFirst) throws Exception {
        // given
        var tx = new TransactionTemplate(manager);
        long[] ids = tx.execute(s -> {
            var seller = users.saveAndFlush(User.of("seller", UUID.randomUUID()+"@example.com", "$2a$10$"+"a".repeat(53), UserRole.SELLER));
            var product = Product.of(seller.getId(), "상품이름", null);
            var variant = product.addVariant(100, List.of());
            products.saveAndFlush(product);
            if (action != 0) inventories.saveAndFlush(Inventory.of(variant.getId(), 10,
                    action == 1 ? InventoryStatus.CLOSED : InventoryStatus.ACTIVE));
            var buyer = users.saveAndFlush(User.of("buyer", UUID.randomUUID()+"@example.com", "$2a$10$"+"a".repeat(53), UserRole.BUYER));
            return new long[]{seller.getId(), product.getId(), variant.getId(), buyer.getId()};
        });
        Runnable deletion = () -> {
            if (wholeProduct) deleteProduct.execute(new DeleteProductCommand(ids[0], ids[1]));
            else deleteVariant.execute(new DeleteVariantCommand(ids[0], ids[2]));
        };
        Runnable use = () -> {
            if (action == 0) create.execute(new CreateInventoryCommand(ids[0], ids[2], 10));
            else if (action == 1) resume.execute(new ResumeInventoryCommand(ids[0], ids[2]));
            else assertThat(order.execute(new com.ecommerce.project.order.internal.application.command.CreateOrderCommand(ids[3],
                    List.of(new com.ecommerce.project.order.internal.application.command.CreateOrderCommand.Item(ids[2], 2, 100L)))))
                    .isInstanceOf(com.ecommerce.project.order.internal.application.result.CreateOrderSuccessResult.class);
        };
        var held = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var connectionId = new CompletableFuture<Long>();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> tx.executeWithoutResult(s -> {
                (deletionFirst ? deletion : use).run();
                held.countDown();
                try { assertThat(release.await(20, TimeUnit.SECONDS)).isTrue(); }
                catch (InterruptedException e) { throw new AssertionError(e); }
            }));
            assertThat(held.await(10, TimeUnit.SECONDS)).isTrue();
            // when
            var creation = executor.submit(() -> tx.executeWithoutResult(s -> {
                connectionId.complete(jdbc.queryForObject("SELECT CONNECTION_ID()", Long.class));
                (deletionFirst ? use : deletion).run();
            }));
            try {
                long id = connectionId.get(10, TimeUnit.SECONDS);
                String url;
                try (var c = dataSource.getConnection()) { url = c.getMetaData().getURL(); }
                try (var observer = java.sql.DriverManager.getConnection(url, "root", "test");
                     var statement = observer.prepareStatement("SELECT COUNT(*) FROM performance_schema.data_lock_waits w JOIN performance_schema.threads t ON t.THREAD_ID=w.REQUESTING_THREAD_ID JOIN performance_schema.data_locks l ON l.ENGINE_LOCK_ID=w.REQUESTING_ENGINE_LOCK_ID WHERE l.OBJECT_NAME='product' AND t.PROCESSLIST_ID=?")) {
                    statement.setLong(1, id);
                    boolean waiting = false;
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                    while (System.nanoTime() < deadline && !creation.isDone()) {
                        try (var rows = statement.executeQuery()) {
                            rows.next();
                            if (rows.getInt(1) == 1) { waiting = true; break; }
                        }
                    }
                    if (creation.isDone()) creation.get(10, TimeUnit.SECONDS);
                    assertThat(waiting).as("MySQL Product 루트 잠금 대기").isTrue();
                    try (var sql = observer.prepareStatement("SELECT trx_query FROM information_schema.innodb_trx WHERE trx_mysql_thread_id=?")) {
                        sql.setLong(1, id);
                        try (var rows = sql.executeQuery()) {
                            assertThat(rows.next()).isTrue();
                            String query = rows.getString(1).toLowerCase(java.util.Locale.ROOT);
                            assertThat(query).contains("product", "for update");
                            System.out.println("MySQL waiting SQL: " + query);
                        }
                    }
                }
            } finally { release.countDown(); }
            first.get(10, TimeUnit.SECONDS);
            // then
            if (deletionFirst) assertThatThrownBy(() -> creation.get(10, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(com.ecommerce.project.global.exception.BusinessException.class);
            else creation.get(10, TimeUnit.SECONDS);
            tx.executeWithoutResult(s -> {
                var product = products.findForChange(ids[1]).orElseThrow();
                assertThat(wholeProduct ? product.getStatus() == ProductStatus.DELETED
                        : product.getVariants().getFirst().getStatus() == VariantStatus.DELETED).isTrue();
                var inventory = inventories.findByVariantIdForUpdate(ids[2]);
                if (action == 0 && deletionFirst) assertThat(inventory).isEmpty();
                else {
                    assertThat(inventory.orElseThrow().getStatus()).isEqualTo(
                            action == 2 && !deletionFirst ? InventoryStatus.CLOSING : InventoryStatus.CLOSED);
                    assertThat(inventory.orElseThrow().getReservedQuantity()).isEqualTo(action == 2 && !deletionFirst ? 2 : 0);
                }
            });
            if (action == 2) {
                assertThat(orders.count()).isEqualTo(deletionFirst ? 0 : 1);
            }
            System.out.println("MySQL deletion race: action="+action+", product="+wholeProduct+", deletionFirst="+deletionFirst);
        }
    }
}
