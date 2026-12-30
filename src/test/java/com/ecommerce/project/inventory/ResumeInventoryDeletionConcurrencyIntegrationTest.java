package com.ecommerce.project.inventory;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.internal.application.command.ResumeInventoryCommand;
import com.ecommerce.project.inventory.internal.application.usecase.ResumeInventoryUseCase;
import com.ecommerce.project.inventory.internal.exception.InventoryErrorCode;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.product.api.LockProductVariantsApi;
import com.ecommerce.project.product.api.request.LockProductVariantsReq;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.persist.UserRepository;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.DisplayName;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.*;

@MySqlSpringBootTest
class ResumeInventoryDeletionConcurrencyIntegrationTest {
    @Autowired com.ecommerce.project.product.internal.application.usecase.DeleteProductUseCase deleteProduct;
    @Autowired com.ecommerce.project.product.internal.application.usecase.DeleteVariantUseCase deleteVariant;
    @Autowired ProductRepository products;
    @Autowired UserRepository users;
    @Autowired InventoryRepository inventories;
    @Autowired LockProductVariantsApi lock;
    @Autowired ResumeInventoryUseCase create;
    @Autowired PlatformTransactionManager manager;
    @Autowired JdbcTemplate jdbc;
    @Autowired javax.sql.DataSource dataSource;

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    @DisplayName("판매 재개는 Product 루트 잠금 대기 후 상품·Variant 삭제와 Inventory 상태를 재확인한다")
    void rejectsAfterWaitingForRootLock(int scenario) throws Exception {
        // given
        var tx = new TransactionTemplate(manager);
        tx.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_REPEATABLE_READ);
        long[] ids = tx.execute(s -> {
            var seller = users.saveAndFlush(User.of("seller", UUID.randomUUID()+"@example.com",
                    "$2a$10$"+"a".repeat(53), UserRole.SELLER));
            var product = Product.of(seller.getId(), "Item", null);
            var variant = product.addVariant(100, List.of());
            products.saveAndFlush(product);
            inventories.saveAndFlush(com.ecommerce.project.inventory.internal.domain.Inventory.of(variant.getId(), 10));
            return new long[]{seller.getId(), product.getId(), variant.getId()};
        });
        var held = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var connectionId = new CompletableFuture<Long>();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var deletion = executor.submit(() -> tx.executeWithoutResult(s -> {
                lock.execute(new LockProductVariantsReq(List.of(ids[2])));
                var product = products.findForChange(ids[1]).orElseThrow();
                if (scenario == 0) deleteProduct.execute(new com.ecommerce.project.product.internal.application.command.DeleteProductCommand(ids[0], ids[1]));
                else if (scenario == 1) deleteVariant.execute(new com.ecommerce.project.product.internal.application.command.DeleteVariantCommand(ids[0], ids[2]));
                else create.execute(new ResumeInventoryCommand(ids[0], ids[2]));
                products.flush();
                held.countDown();
                try { assertThat(release.await(20, TimeUnit.SECONDS)).isTrue(); }
                catch (InterruptedException e) { throw new AssertionError(e); }
            }));
            assertThat(held.await(10, TimeUnit.SECONDS)).isTrue();
            // when
            var creation = executor.submit(() -> tx.execute(s -> {
                connectionId.complete(jdbc.queryForObject("SELECT CONNECTION_ID()", Long.class));
                return create.execute(new ResumeInventoryCommand(ids[0], ids[2]));
            }));
            try {
                long id = connectionId.get(10, TimeUnit.SECONDS);
                String url;
                try (var c = dataSource.getConnection()) { url = c.getMetaData().getURL(); }
                try (var observer = java.sql.DriverManager.getConnection(url, "root", "test");
                     var statement = observer.prepareStatement("SELECT COUNT(*) FROM performance_schema.data_lock_waits w JOIN performance_schema.threads t ON t.THREAD_ID=w.REQUESTING_THREAD_ID WHERE t.PROCESSLIST_ID=?")) {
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
                }
            } finally { release.countDown(); }
            // then
            deletion.get(10, TimeUnit.SECONDS);
            System.out.println(jdbc.queryForList("EXPLAIN SELECT product_id FROM product WHERE product_id="+ids[1]+" FOR UPDATE"));
            assertThatThrownBy(() -> creation.get(10, TimeUnit.SECONDS))
                    .satisfies(error -> {
                        assertThat(error.getCause()).isInstanceOf(BusinessException.class);
                        assertThat(((BusinessException) error.getCause()).getErrorCode())
                                .isEqualTo(scenario == 2 ? InventoryErrorCode.INVENTORY_NOT_CLOSED
                                        : InventoryErrorCode.VARIANT_NOT_ACTIVE);
                    });
            assertThat(inventories.findByVariantId(ids[2]).isPresent()).isTrue();
            var snapshot = tx.execute(s -> lock.execute(new LockProductVariantsReq(List.of(ids[2]))).variants().getFirst());
            if (scenario < 2) {
                assertThat(scenario == 0 ? snapshot.productDeleted() : snapshot.variantDeleted()).isTrue();
            } else {
                var inventory = inventories.findByVariantId(ids[2]).orElseThrow();
                assertThat(inventory.getTotalQuantity()).isEqualTo(10);
                assertThat(inventory.getStatus()).isEqualTo(
                        com.ecommerce.project.inventory.internal.domain.InventoryStatus.ACTIVE);
            }
        }
    }
}
