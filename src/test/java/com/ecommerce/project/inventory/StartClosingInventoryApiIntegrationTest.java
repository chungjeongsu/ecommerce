package com.ecommerce.project.inventory;

import com.ecommerce.project.inventory.api.StartClosingInventoryApi;
import com.ecommerce.project.inventory.api.request.StartClosingInventoryReq;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.*;

@MySqlSpringBootTest
class StartClosingInventoryApiIntegrationTest {
    @Autowired StartClosingInventoryApi api;
    @Autowired InventoryRepository inventories;
    @Autowired PlatformTransactionManager manager;
    @Autowired JdbcTemplate jdbc;

    @Test
    @DisplayName("중복·없는 재고·혼합 상태를 일괄 마감하고 수량과 예약 이력을 보존한다")
    void closesMixedBatch() {
        // given
        var tx = new TransactionTemplate(manager);
        tx.executeWithoutResult(s -> {
            var active = Inventory.of(901L, 10, InventoryStatus.ACTIVE);
            active.reserve(1L, 1L, 3);
            var closing = Inventory.of(902L, 9, InventoryStatus.ACTIVE);
            closing.reserve(2L, 2L, 2);
            closing.startClosing();
            inventories.saveAllAndFlush(List.of(active, closing, Inventory.of(903L, 8),
                    Inventory.of(904L, 7, InventoryStatus.ACTIVE)));
        });
        // when
        assertThat(api.execute(new StartClosingInventoryReq(List.of(904L, 902L, 901L, 903L, 901L, 999L))).found()).isTrue();
        // then
        tx.executeWithoutResult(s -> {
            var all = inventories.findAllByVariantIdInForUpdateOrderById(List.of(901L, 902L, 903L, 904L));
            assertThat(all).extracting(Inventory::getStatus).containsExactly(
                    InventoryStatus.CLOSING, InventoryStatus.CLOSING, InventoryStatus.CLOSED, InventoryStatus.CLOSED);
            assertThat(all).extracting(Inventory::getTotalQuantity).containsExactly(10, 9, 8, 7);
            assertThat(all).extracting(Inventory::getAllocatedQuantity).containsExactly(3, 2, 0, 0);
        });
    }

    @Test
    @DisplayName("배치의 일부 UPDATE가 실패하면 앞선 마감과 호출자 변경도 함께 롤백한다")
    void rollsBackFailedBatch() throws Exception {
        // given
        inventories.saveAllAndFlush(List.of(Inventory.of(901L, 10, InventoryStatus.ACTIVE),
                Inventory.of(902L, 10, InventoryStatus.ACTIVE)));
        String url;
        try (var c = jdbc.getDataSource().getConnection()) { url = c.getMetaData().getURL(); }
        var admin = new JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource(url, "root", "test"));
        admin.execute("CREATE TRIGGER task004_fail_close BEFORE UPDATE ON inventory FOR EACH ROW BEGIN IF NEW.variant_id = 902 THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'batch failure'; END IF; END");
        try {
            // when & then
            assertThatThrownBy(() -> new TransactionTemplate(manager).executeWithoutResult(s ->
                    api.execute(new StartClosingInventoryReq(List.of(901L, 902L))))).isInstanceOf(RuntimeException.class);
            assertThat(inventories.findAll()).extracting(Inventory::getStatus)
                    .containsOnly(InventoryStatus.ACTIVE);
        } finally {
            admin.execute("DROP TRIGGER task004_fail_close");
        }
    }
}
