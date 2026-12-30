package com.ecommerce.project.product;

import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MySQLContainer;
import static org.assertj.core.api.Assertions.*;

class ProductDeletionModelMigrationIntegrationTest {
    @Test
    @DisplayName("기존 상품과 Variant 상태 조합을 전환해도 재고 판매 중지와 식별자를 보존한다")
    void upgradesLegacyCombinations() throws Exception {
        // given
        try (var mysql = new MySQLContainer<>("mysql:8.4")) {
            mysql.start();
            Flyway.configure().dataSource(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword())
                    .target("8").load().migrate();
            try (var connection = DriverManager.getConnection(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword());
                 var sql = connection.createStatement()) {
                int id = 0;
                for (String product : new String[]{"ON_SALE", "STOPPED"}) {
                    for (String variant : new String[]{"ACTIVE", "STOPPED"}) {
                        for (String inventory : new String[]{"NONE", "ACTIVE", "CLOSING", "CLOSED"}) {
                            id++;
                            sql.executeUpdate("INSERT INTO product VALUES ("+id+",1,'상품"+id+"',NULL,'"+product+"')");
                            sql.executeUpdate("INSERT INTO variant VALUES ("+id+","+id+",100,'"+variant+"')");
                            if (!inventory.equals("NONE")) sql.executeUpdate("INSERT INTO inventory VALUES ("+id+","+id+",10,'"+inventory+"')");
                        }
                    }
                }
                sql.executeUpdate("INSERT INTO inventory_reservation VALUES (1,6,1,1,1,'RESERVED')");
                // when
                Flyway.configure().dataSource(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword()).load().migrate();
                // then
                try (var rows = sql.executeQuery("SELECT COUNT(*) FROM product WHERE product_status='ACTIVE'")) {
                    rows.next(); assertThat(rows.getInt(1)).isEqualTo(16);
                }
                try (var rows = sql.executeQuery("SELECT inventory_id, inventory_status FROM inventory ORDER BY inventory_id")) {
                    while (rows.next()) {
                        int key = rows.getInt(1);
                        String expected = (key % 4 == 3 || key == 6) ? "CLOSING" : key == 2 ? "ACTIVE" : "CLOSED";
                        assertThat(rows.getString(2)).as("inventory %s", key).isEqualTo(expected);
                    }
                }
                assertThatThrownBy(() -> sql.executeUpdate("UPDATE variant SET variant_status='STOPPED'"))
                        .isInstanceOf(java.sql.SQLException.class);
            }
        }
    }
}
