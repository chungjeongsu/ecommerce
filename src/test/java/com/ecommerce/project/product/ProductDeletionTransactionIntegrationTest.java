package com.ecommerce.project.product;

import com.ecommerce.project.product.internal.application.usecase.DeleteProductUseCase;
import com.ecommerce.project.product.internal.application.command.DeleteProductCommand;
import com.ecommerce.project.product.internal.domain.*;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.inventory.internal.domain.*;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.inventory.api.*;
import com.ecommerce.project.inventory.api.request.*;
import com.ecommerce.project.user.internal.domain.*;
import com.ecommerce.project.user.internal.persist.UserRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.*;

@MySqlSpringBootTest
class ProductDeletionTransactionIntegrationTest {
    @Autowired DeleteProductUseCase deletion;
    @Autowired ProductRepository products;
    @Autowired InventoryRepository inventories;
    @Autowired UserRepository users;
    @Autowired PlatformTransactionManager manager;
    @Autowired JdbcTemplate jdbc;
    @Autowired javax.sql.DataSource dataSource;
    @Autowired ConfirmInventoryReservationApi confirm;
    @Autowired ReleaseInventoryReservationApi release;

    @Test
    @DisplayName("후반 재고 UPDATE 실패는 앞선 마감과 상품 삭제를 모두 롤백한다")
    void rollsBackWholeBatch() throws Exception {
        // given
        var tx = new TransactionTemplate(manager);
        long[] ids = tx.execute(s -> {
            var seller = users.saveAndFlush(User.of("seller", UUID.randomUUID()+"@example.com", "$2a$10$"+"a".repeat(53), UserRole.SELLER));
            var product = Product.of(seller.getId(), "상품이름", null);
            var option = product.addOption("색상", "빨강", "파랑");
            var first = product.addVariant(100, List.of(option.getOptionValues().get(0)));
            var second = product.addVariant(200, List.of(option.getOptionValues().get(1)));
            product.deleteVariant(second);
            products.saveAndFlush(product);
            inventories.saveAndFlush(Inventory.of(first.getId(), 10, InventoryStatus.ACTIVE));
            var last = inventories.saveAndFlush(Inventory.of(second.getId(), 10, InventoryStatus.ACTIVE));
            return new long[]{seller.getId(), product.getId(), last.getId()};
        });
        executeTriggerSql("CREATE TRIGGER fail_deletion_batch BEFORE UPDATE ON inventory FOR EACH ROW BEGIN IF OLD.inventory_id = "+ids[2]+" THEN IF (SELECT COUNT(*) FROM inventory WHERE inventory_id < OLD.inventory_id AND inventory_status='CLOSED') = 0 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='earlier inventory did not close'; END IF; SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='injected closing failure'; END IF; END");
        // when & then
        try {
            assertThatThrownBy(() -> deletion.execute(new DeleteProductCommand(ids[0], ids[1])))
                    .hasRootCauseMessage("injected closing failure");
        } finally { executeTriggerSql("DROP TRIGGER fail_deletion_batch"); }
        tx.executeWithoutResult(s -> {
            var product = products.findForChange(ids[1]).orElseThrow();
            assertThat(product.getStatus()).isEqualTo(ProductStatus.ACTIVE);
            assertThat(product.getVariants()).extracting(Variant::getStatus).containsExactly(VariantStatus.ACTIVE, VariantStatus.DELETED);
            assertThat(inventories.findAll()).extracting(Inventory::getStatus).containsOnly(InventoryStatus.ACTIVE);
        });
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    @DisplayName("상품 삭제는 기존 예약을 보존하고 삭제 후 확정과 해제를 허용한다")
    void preservesReservations(boolean successfulPayment) {
        // given
        var tx = new TransactionTemplate(manager);
        long[] ids = tx.execute(s -> {
            var seller = users.saveAndFlush(User.of("seller", UUID.randomUUID()+"@example.com", "$2a$10$"+"a".repeat(53), UserRole.SELLER));
            var product = Product.of(seller.getId(), "상품이름", null);
            var variant = product.addVariant(100, List.of());
            products.saveAndFlush(product);
            var inventory = Inventory.of(variant.getId(), 10, InventoryStatus.ACTIVE);
            inventory.reserve(100L, 200L, 2);
            inventories.saveAndFlush(inventory);
            return new long[]{seller.getId(), product.getId(), variant.getId()};
        });
        // when
        deletion.execute(new DeleteProductCommand(ids[0], ids[1]));
        tx.executeWithoutResult(s -> {
            var inventory = inventories.findByVariantIdForUpdate(ids[2]).orElseThrow();
            assertThat(inventory.getStatus()).isEqualTo(InventoryStatus.CLOSING);
            assertThat(inventory.getReservedQuantity()).isEqualTo(2);
        });
        if (successfulPayment) confirm.execute(new ConfirmInventoryReservationReq(100L));
        else release.execute(new ReleaseInventoryReservationReq(100L));
        // then
        tx.executeWithoutResult(s -> {
            var product = products.findForChange(ids[1]).orElseThrow();
            assertThat(product.getStatus()).isEqualTo(ProductStatus.DELETED);
            assertThat(product.getVariants().getFirst().getStatus()).isEqualTo(VariantStatus.ACTIVE);
            var inventory = inventories.findByVariantIdForUpdate(ids[2]).orElseThrow();
            assertThat(inventory.getStatus()).isEqualTo(InventoryStatus.CLOSED);
            assertThat(inventory.getTotalQuantity()).isEqualTo(10);
            assertThat(inventory.getReservations().getFirst().getStatus()).isEqualTo(successfulPayment ? InventoryReservationStatus.CONFIRMED : InventoryReservationStatus.RELEASED);
        });
    }
    private void executeTriggerSql(String sql) throws Exception {
        String url;
        try (var connection = dataSource.getConnection()) { url = connection.getMetaData().getURL(); }
        try (var connection = java.sql.DriverManager.getConnection(url, "root", "test");
             var statement = connection.createStatement()) { statement.execute(sql); }
    }
}
