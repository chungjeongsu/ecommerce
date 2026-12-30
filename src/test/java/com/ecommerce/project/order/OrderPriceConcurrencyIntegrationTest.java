package com.ecommerce.project.order;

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
class OrderPriceConcurrencyIntegrationTest {
    @Autowired ProductRepository products;
    @Autowired UserRepository users;
    @Autowired InventoryRepository inventories;
    @Autowired DeleteProductUseCase deleteProduct;
    @Autowired UpdateVariantPriceUseCase changePrice;
    @Autowired com.ecommerce.project.order.internal.application.usecase.CreateOrderUseCase order;
    @Autowired com.ecommerce.project.order.internal.persist.OrderRepository orders;
    @Autowired PlatformTransactionManager manager;
    @Autowired JdbcTemplate jdbc;
    @Autowired javax.sql.DataSource dataSource;

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    @DisplayName("일반 선조회 후 미반영 상품 변경은 주문 스냅샷과 후속 변경 감지 및 상위 커밋·롤백에 참여한다")
    void preservesPendingChangesInOuterTransaction(boolean rollback) {
        // given
        var tx = new TransactionTemplate(manager);
        long[] ids = tx.execute(status -> {
            var seller = users.saveAndFlush(User.of("seller", UUID.randomUUID()+"@example.com", "$2a$10$"+"a".repeat(53), UserRole.SELLER));
            var product = Product.of(seller.getId(), "기존상품", null);
            var variant = product.addVariant(100, List.of());
            products.saveAndFlush(product);
            inventories.saveAndFlush(Inventory.of(variant.getId(), 10, InventoryStatus.ACTIVE));
            var buyer = users.saveAndFlush(User.of("buyer", UUID.randomUUID()+"@example.com", "$2a$10$"+"a".repeat(53), UserRole.BUYER));
            return new long[]{product.getId(), variant.getId(), buyer.getId()};
        });
        // when
        tx.executeWithoutResult(status -> {
            var product = products.findById(ids[0]).orElseThrow();
            var variant = product.getVariants().getFirst();
            product.changeName("변경상품");
            product.changeVariantPrice(variant, 200);
            var result = order.execute(new com.ecommerce.project.order.internal.application.command.CreateOrderCommand(ids[2],
                    List.of(new com.ecommerce.project.order.internal.application.command.CreateOrderCommand.Item(ids[1], 2, 200L))));
            assertThat(result).isInstanceOf(com.ecommerce.project.order.internal.application.result.CreateOrderSuccessResult.class);
            assertThat(product.getName()).isEqualTo("변경상품");
            assertThat(variant.getPrice()).isEqualTo(200);
            assertThat(jdbc.queryForObject("select product_name from order_item", String.class)).isEqualTo("변경상품");
            assertThat(jdbc.queryForObject("select unit_price from order_item", Integer.class)).isEqualTo(200);
            product.changeName("후속상품");
            product.changeVariantPrice(variant, 300);
            if (rollback) status.setRollbackOnly();
        });
        // then
        tx.executeWithoutResult(status -> {
            var product = products.findById(ids[0]).orElseThrow();
            assertThat(product.getName()).isEqualTo(rollback ? "기존상품" : "후속상품");
            assertThat(product.getVariants().getFirst().getPrice()).isEqualTo(rollback ? 100 : 300);
            assertThat(inventories.findByVariantIdForUpdate(ids[1]).orElseThrow().getReservedQuantity()).isEqualTo(rollback ? 0 : 2);
        });
        assertThat(orders.count()).isEqualTo(rollback ? 0 : 1);
        assertThat(jdbc.queryForObject("select count(*) from inventory_reservation", Integer.class)).isEqualTo(rollback ? 0 : 1);
        if (!rollback) {
            assertThat(jdbc.queryForObject("select product_name from order_item", String.class)).isEqualTo("변경상품");
            assertThat(jdbc.queryForObject("select unit_price from order_item", Integer.class)).isEqualTo(200);
        }
    }

    @ParameterizedTest
    @CsvSource({"true,true", "true,false", "false,true", "false,false"})
    @DisplayName("가격 변경·삭제와 주문은 양쪽 선행 순서에서 Product 잠금으로 직렬화된다")
    void serializesPriceAndDeletion(boolean priceChange, boolean deletionFirst) throws Exception {
        // given
        var tx = new TransactionTemplate(manager);
        long[] ids = tx.execute(s -> {
            var seller = users.saveAndFlush(User.of("seller", UUID.randomUUID()+"@example.com", "$2a$10$"+"a".repeat(53), UserRole.SELLER));
            var product = Product.of(seller.getId(), "상품이름", null);
            var variant = product.addVariant(100, List.of());
            products.saveAndFlush(product);
            inventories.saveAndFlush(Inventory.of(variant.getId(), 10, InventoryStatus.ACTIVE));
            var buyer = users.saveAndFlush(User.of("buyer", UUID.randomUUID()+"@example.com", "$2a$10$"+"a".repeat(53), UserRole.BUYER));
            return new long[]{seller.getId(), product.getId(), variant.getId(), buyer.getId()};
        });
        Runnable deletion = () -> {
            if (priceChange) changePrice.execute(new UpdateVariantPriceCommand(ids[0], ids[2], 200));
            else deleteProduct.execute(new DeleteProductCommand(ids[0], ids[1]));
        };
        Runnable use = () -> assertThat(order.execute(new com.ecommerce.project.order.internal.application.command.CreateOrderCommand(ids[3],
                List.of(new com.ecommerce.project.order.internal.application.command.CreateOrderCommand.Item(ids[2], 2, 100L)))))
                .isInstanceOf(com.ecommerce.project.order.internal.application.result.CreateOrderSuccessResult.class);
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
            if (deletionFirst) {
                var failure = org.junit.jupiter.api.Assertions.assertThrows(ExecutionException.class,
                        () -> creation.get(10, TimeUnit.SECONDS));
                var business = org.junit.jupiter.api.Assertions.assertInstanceOf(
                        com.ecommerce.project.global.exception.BusinessException.class, failure.getCause());
                assertThat(business.getErrorCode()).isEqualTo(priceChange
                        ? com.ecommerce.project.order.internal.exception.OrderErrorCode.PRICE_CHANGED
                        : com.ecommerce.project.order.internal.exception.OrderErrorCode.ITEM_NOT_ORDERABLE);
            } else creation.get(10, TimeUnit.SECONDS);
            tx.executeWithoutResult(s -> {
                var product = products.findForChange(ids[1]).orElseThrow();
                assertThat(product.getStatus()).isEqualTo(priceChange ? ProductStatus.ACTIVE : ProductStatus.DELETED);
                assertThat(product.getVariants().getFirst().getPrice()).isEqualTo(priceChange ? 200 : 100);
                var inventory = inventories.findByVariantIdForUpdate(ids[2]).orElseThrow();
                assertThat(inventory.getReservedQuantity()).isEqualTo(deletionFirst ? 0 : 2);
                assertThat(inventory.getStatus()).isEqualTo(priceChange ? InventoryStatus.ACTIVE : deletionFirst ? InventoryStatus.CLOSED : InventoryStatus.CLOSING);
            });
            assertThat(orders.count()).isEqualTo(deletionFirst ? 0 : 1);
            assertThat(jdbc.queryForObject("select count(*) from inventory_reservation", Integer.class)).isEqualTo(deletionFirst ? 0 : 1);
            if (!deletionFirst) {
                assertThat(jdbc.queryForObject("select unit_price from order_item", Integer.class)).isEqualTo(100);
                assertThat(jdbc.queryForObject("select product_name from order_item", String.class)).isEqualTo("상품이름");
                assertThat(jdbc.queryForObject("select inventory_reservation_status from inventory_reservation", String.class)).isEqualTo("RESERVED");
            }
        }
    }
}
