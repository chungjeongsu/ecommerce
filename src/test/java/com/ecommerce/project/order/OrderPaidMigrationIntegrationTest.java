package com.ecommerce.project.order;

import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.containers.MySQLContainer;
import static org.assertj.core.api.Assertions.*;

@org.testcontainers.junit.jupiter.Testcontainers
class OrderPaidMigrationIntegrationTest {
    @org.testcontainers.junit.jupiter.Container
    static final MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.4");

    @org.junit.jupiter.api.BeforeEach
    void cleanDatabase() {
        Flyway.configure().dataSource(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword()).cleanDisabled(false).load().clean();
    }
    @Test
    @DisplayName("빈 DB는 최종 주문 상태 제약까지 적용된다")
    void emptyDatabase() throws Exception {
        // given
        {
            // when
            Flyway.configure().dataSource(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword()).load().migrate();
            // then
            try (var c = DriverManager.getConnection(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword()); var s = c.createStatement()) {
                assertThatThrownBy(() -> s.executeUpdate("INSERT INTO orders VALUES(1,UUID_TO_BIN(UUID()),1,'READY',NOW(),DATE_ADD(NOW(),INTERVAL 1 DAY))")).isInstanceOf(java.sql.SQLException.class);
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"VALID", "NO_DONE", "DUPLICATE_DONE", "AMOUNT", "MISSING", "QUANTITY", "RELEASED", "EXTRA"})
    @DisplayName("V8 데이터의 정확한 성공만 전환하고 모순은 변경 전에 거부한다")
    void upgradesOnlyConsistentData(String fault) throws Exception {
        // given
        {
            Flyway.configure().dataSource(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword()).target("8").load().migrate();
            try (var c = DriverManager.getConnection(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword()); var s = c.createStatement()) {
                s.executeUpdate("INSERT INTO orders VALUES(1,UUID_TO_BIN(UUID()),1,'PAID',NOW(),DATE_ADD(NOW(),INTERVAL 1 DAY)),(2,UUID_TO_BIN(UUID()),1,'READY',NOW(),DATE_ADD(NOW(),INTERVAL 1 DAY))");
                s.executeUpdate("INSERT INTO order_item VALUES(1,1,1,'상품',NULL,100,2)");
                s.executeUpdate("INSERT INTO inventory VALUES(1,1,10,'ACTIVE')");
                s.executeUpdate("INSERT INTO inventory_reservation VALUES(1,1,1,1,2,'CONFIRMED')");
                s.executeUpdate("INSERT INTO payment(payment_id,order_id,amount,payment_status,pg_order_id,pg_payment_key,pg_approval_idempotency_key,created_at,expires_at) VALUES(1,1,200,'DONE','pg','key','idem',NOW(),DATE_ADD(NOW(),INTERVAL 1 DAY)),(2,2,200,'READY','pg2',NULL,'idem2',NOW(),DATE_ADD(NOW(),INTERVAL 1 DAY))");
                switch (fault) {
                    case "NO_DONE" -> s.executeUpdate("UPDATE payment SET payment_status='ABORTED' WHERE payment_id=1");
                    case "DUPLICATE_DONE" -> s.executeUpdate("INSERT INTO payment(payment_id,order_id,amount,payment_status,pg_order_id,pg_payment_key,pg_approval_idempotency_key,created_at,expires_at) VALUES(3,1,200,'DONE','pg3','key3','idem3',NOW(),DATE_ADD(NOW(),INTERVAL 1 DAY))");
                    case "AMOUNT" -> s.executeUpdate("UPDATE payment SET amount=201 WHERE payment_id=1");
                    case "MISSING" -> s.executeUpdate("DELETE FROM inventory_reservation");
                    case "QUANTITY" -> s.executeUpdate("UPDATE inventory_reservation SET quantity=1");
                    case "RELEASED" -> s.executeUpdate("UPDATE inventory_reservation SET inventory_reservation_status='RELEASED'");
                    case "EXTRA" -> { s.executeUpdate("INSERT INTO inventory VALUES(2,2,10,'ACTIVE')"); s.executeUpdate("INSERT INTO inventory_reservation VALUES(2,2,1,2,1,'CONFIRMED')"); }
                    default -> { }
                }
                var flyway = Flyway.configure().dataSource(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword()).load();
                // when & then
                if (fault.equals("VALID")) {
                    flyway.migrate();
                    try (var rows = s.executeQuery("SELECT order_status FROM orders ORDER BY order_id")) {
                        while (rows.next()) assertThat(rows.getString(1)).isEqualTo("ACCEPTED");
                    }
                    for (String forbidden : new String[]{"READY", "PAID"}) assertThatThrownBy(() -> s.executeUpdate("UPDATE orders SET order_status='"+forbidden+"' WHERE order_id=1")).isInstanceOf(java.sql.SQLException.class);
                    try (var rows = s.executeQuery("SELECT payment_status,amount FROM payment WHERE payment_id=2")) {
                        rows.next(); assertThat(rows.getString(1)).isEqualTo("READY"); assertThat(rows.getLong(2)).isEqualTo(200);
                    }
                } else {
                    assertThatThrownBy(flyway::migrate).hasStackTraceContaining("V11: inconsistent PAID");
                    try (var rows = s.executeQuery("SELECT order_status FROM orders ORDER BY order_id")) {
                        rows.next(); assertThat(rows.getString(1)).isEqualTo("PAID"); rows.next(); assertThat(rows.getString(1)).isEqualTo("READY");
                    }
                }
            }
        }
    }
}
