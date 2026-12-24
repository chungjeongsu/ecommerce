package com.ecommerce.project.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ecommerce.project.inventory.api.ReserveInventoryApi;
import com.ecommerce.project.inventory.api.request.ReserveInventoryReq;
import com.ecommerce.project.inventory.api.response.ReserveInventoryRes;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class InventoryModuleBoundaryTest {

    @Test
    @DisplayName("주문 모듈은 재고 예약 공개 계약만으로 요청하고 응답을 받을 수 있다")
    void order_module_uses_the_public_inventory_reservation_contract() {
        // given
        ReserveInventoryReq request = new ReserveInventoryReq(100L,
                List.of(new ReserveInventoryReq.OrderItem(101L, 10L, 2)));
        AtomicReference<ReserveInventoryReq> receivedRequest = new AtomicReference<>();
        ReserveInventoryApi api = received -> {
            receivedRequest.set(received);
            return new ReserveInventoryRes(true, List.of());
        };

        // when
        ReserveInventoryRes response = api.execute(request);

        // then
        assertEquals(request, receivedRequest.get());
        assertTrue(response.reserved());
        assertTrue(response.shortages().isEmpty());
    }

    @Test
    @DisplayName("주문 모듈의 Inventory 참조는 공개 API 패키지에 한정된다")
    void order_module_does_not_reference_inventory_internal_packages() throws IOException {
        // given
        Path orderSourceDirectory = Path.of("src/main/java/com/ecommerce/project/order");

        // when
        List<String> inventoryReferences;
        try (Stream<Path> sourceFiles = Files.walk(orderSourceDirectory)) {
            inventoryReferences = sourceFiles
                    .filter(path -> path.toString().endsWith(".java"))
                    .flatMap(path -> {
                        try {
                            return Files.lines(path);
                        } catch (IOException exception) {
                            throw new IllegalStateException(exception);
                        }
                    })
                    .filter(line -> line.contains("com.ecommerce.project.inventory."))
                    .toList();
        }

        // then
        assertTrue(inventoryReferences.stream()
                .allMatch(line -> line.contains("com.ecommerce.project.inventory.api.")),
                () -> "주문 모듈이 재고 내부 패키지를 참조합니다: " + inventoryReferences);
    }
}
