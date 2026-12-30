package com.ecommerce.project.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.internal.application.command.UpdateInventoryCommand;
import com.ecommerce.project.inventory.internal.application.usecase.UpdateInventoryUseCase;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.inventory.internal.exception.InventoryErrorCode;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.persist.UserRepository;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@MySqlSpringBootTest
@AutoConfigureMockMvc
class UpdateInventoryApiIntegrationTest {
    private static final String PASSWORD_HASH = "$2a$10$" + "a".repeat(53);

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired ProductRepository productRepository;
    @Autowired InventoryRepository inventoryRepository;
    @Autowired UpdateInventoryUseCase updateInventoryUseCase;
    @Autowired PlatformTransactionManager transactionManager;

    @Test
    @DisplayName("재고 수량을 늘리거나 예약량 이상으로 줄이고 예약을 보존한다")
    void updates_quantity_and_preserves_reservation() throws Exception {
        // given
        Long[] ids = new TransactionTemplate(transactionManager).execute(status -> {
            User seller = userRepository.saveAndFlush(User.of(
                    "seller", "inventory-update-" + UUID.randomUUID() + "@example.com", PASSWORD_HASH, UserRole.SELLER));
            Product product = Product.of(seller.getId(), "Item", null);
            var variant = product.addVariant(10000, List.of());
            productRepository.saveAndFlush(product);
            Inventory inventory = Inventory.of(variant.getId(), 10);
            inventory.resume();
            inventory.reserve(101L, 201L, 3);
            inventoryRepository.saveAndFlush(inventory);
            return new Long[] {seller.getId(), variant.getId()};
        });
        Long sellerId = ids[0];
        Long variantId = ids[1];

        // when & then
        mockMvc.perform(patch("/variants/{variantId}/inventory/quantity", variantId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"totalQuantity\":15}".formatted(sellerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalQuantity").value(15))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        mockMvc.perform(patch("/variants/{variantId}/inventory/quantity", variantId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"totalQuantity\":8}".formatted(sellerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalQuantity").value(8));

        int[] saved = new TransactionTemplate(transactionManager).execute(status -> {
            Inventory inventory = inventoryRepository.findByVariantIdForUpdate(variantId).orElseThrow();
            return new int[] {inventory.getTotalQuantity(), inventory.getReservedQuantity(),
                    inventory.getReservations().size()};
        });
        assertEquals(8, saved[0]);
        assertEquals(3, saved[1]);
        assertEquals(1, saved[2]);

        // when: 확정 이력만 남은 종료 재고를 배정량까지 정정한다
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Inventory inventory = inventoryRepository.findByVariantIdForUpdate(variantId).orElseThrow();
            inventory.confirmReservation(inventory.getReservations().getFirst());
            inventory.startClosingAndCloseIfFinished();
        });
        mockMvc.perform(patch("/variants/{variantId}/inventory/quantity", variantId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"totalQuantity\":3}".formatted(sellerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalQuantity").value(3))
                .andExpect(jsonPath("$.status").value("CLOSED"));
        mockMvc.perform(patch("/variants/{variantId}/inventory/quantity", variantId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"totalQuantity\":2}".formatted(sellerId)))
                .andExpect(status().isConflict());
        // then
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Inventory inventory = inventoryRepository.findByVariantIdForUpdate(variantId).orElseThrow();
            assertEquals(3, inventory.getTotalQuantity());
            assertEquals(3, inventory.getAllocatedQuantity());
            assertEquals(0, inventory.getAvailableQuantity());
            assertEquals(InventoryStatus.CLOSED, inventory.getStatus());
        });
    }

    @Test
    @DisplayName("배정 미만과 마감 중 정정은 거부하고 종료 재고는 정정한다")
    void rejects_reserved_quantity_and_non_active_inventory() throws Exception {
        // given
        Long[] ids = new TransactionTemplate(transactionManager).execute(status -> {
            User seller = userRepository.saveAndFlush(User.of(
                    "seller", "inventory-update-state-" + UUID.randomUUID() + "@example.com", PASSWORD_HASH,
                    UserRole.SELLER));
            Product reservedProduct = Product.of(seller.getId(), "Reserved", null);
            var reservedVariant = reservedProduct.addVariant(10000, List.of());
            productRepository.saveAndFlush(reservedProduct);
            Product closingProduct = Product.of(seller.getId(), "Closing", null);
            var closingVariant = closingProduct.addVariant(10000, List.of());
            productRepository.saveAndFlush(closingProduct);
            Product closedProduct = Product.of(seller.getId(), "Closed", null);
            var closedVariant = closedProduct.addVariant(10000, List.of());
            productRepository.saveAndFlush(closedProduct);

            Inventory reservedInventory = Inventory.of(reservedVariant.getId(), 10);

            reservedInventory.resume();
            reservedInventory.confirmReservation(reservedInventory.reserve(102L, 202L, 3));
            inventoryRepository.saveAndFlush(reservedInventory);
            Inventory closingInventory = Inventory.of(closingVariant.getId(), 10);
            closingInventory.resume();
            closingInventory.startClosing();
            inventoryRepository.saveAndFlush(closingInventory);
            inventoryRepository.saveAndFlush(Inventory.of(closedVariant.getId(), 10, InventoryStatus.CLOSED));
            return new Long[] {seller.getId(), reservedVariant.getId(), closingVariant.getId(), closedVariant.getId()};
        });
        Long sellerId = ids[0];

        // when & then
        mockMvc.perform(patch("/variants/{variantId}/inventory/quantity", ids[1])
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"totalQuantity\":2}".formatted(sellerId)))
                .andExpect(status().isConflict());
        mockMvc.perform(patch("/variants/{variantId}/inventory/quantity", ids[2])
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"totalQuantity\":15}".formatted(sellerId)))
                .andExpect(status().isConflict());
        mockMvc.perform(patch("/variants/{variantId}/inventory/quantity", ids[3])
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"totalQuantity\":15}".formatted(sellerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalQuantity").value(15))
                .andExpect(jsonPath("$.status").value("CLOSED"));

        assertEquals(10, inventoryRepository.findByVariantId(ids[1]).orElseThrow().getTotalQuantity());
        assertEquals(InventoryStatus.CLOSING, inventoryRepository.findByVariantId(ids[2]).orElseThrow().getStatus());
        assertEquals(InventoryStatus.CLOSED, inventoryRepository.findByVariantId(ids[3]).orElseThrow().getStatus());
    }

    @Test
    @DisplayName("판매자 권한과 Variant 소유권 및 요청 수량을 검증한다")
    void rejects_invalid_seller_owner_and_quantity() throws Exception {
        // given
        Long[] ids = new TransactionTemplate(transactionManager).execute(status -> {
            User seller = userRepository.saveAndFlush(User.of(
                    "seller", "inventory-update-owner-" + UUID.randomUUID() + "@example.com", PASSWORD_HASH,
                    UserRole.SELLER));
            User otherSeller = userRepository.saveAndFlush(User.of(
                    "other", "inventory-update-other-" + UUID.randomUUID() + "@example.com", PASSWORD_HASH,
                    UserRole.SELLER));
            User buyer = userRepository.saveAndFlush(User.of(
                    "buyer", "inventory-update-buyer-" + UUID.randomUUID() + "@example.com", PASSWORD_HASH,
                    UserRole.BUYER));
            Product product = Product.of(seller.getId(), "Item", null);
            var variant = product.addVariant(10000, List.of());
            productRepository.saveAndFlush(product);
            Inventory preparedInventory = Inventory.of(variant.getId(), 10);
            preparedInventory.resume();
            inventoryRepository.saveAndFlush(preparedInventory);
            return new Long[] {seller.getId(), otherSeller.getId(), buyer.getId(), variant.getId()};
        });

        // when & then
        mockMvc.perform(patch("/variants/{variantId}/inventory/quantity", ids[3])
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"totalQuantity\":8}".formatted(ids[1])))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/variants/{variantId}/inventory/quantity", ids[3])
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"totalQuantity\":8}".formatted(ids[2])))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/variants/{variantId}/inventory/quantity", ids[3])
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"totalQuantity\":-1}".formatted(ids[0])))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/variants/{variantId}/inventory/quantity", ids[3])
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d}".formatted(ids[0])))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/variants/0/inventory/quantity")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerId\":%d,\"totalQuantity\":8}".formatted(ids[0])))
                .andExpect(status().isBadRequest());

        assertTrue(inventoryRepository.findByVariantId(ids[3]).isPresent());
        assertEquals(10, inventoryRepository.findByVariantId(ids[3]).orElseThrow().getTotalQuantity());
    }

    @Test
    @DisplayName("UseCase 조회 후 예약이 커밋되면 최신 예약량 미만으로 재고를 변경할 수 없다")
    void does_not_update_below_reservations_committed_while_waiting_for_inventory_lock() throws Exception {
        // given
        Long[] ids = new TransactionTemplate(transactionManager).execute(status -> {
            User seller = userRepository.saveAndFlush(User.of(
                    "seller", "inventory-update-race-" + UUID.randomUUID() + "@example.com", PASSWORD_HASH,
                    UserRole.SELLER));
            Product product = Product.of(seller.getId(), "RaceItem", null);
            var variant = product.addVariant(10000, List.of());
            productRepository.saveAndFlush(product);
            Inventory preparedInventory = Inventory.of(variant.getId(), 10);
            preparedInventory.resume();
            inventoryRepository.saveAndFlush(preparedInventory);
            return new Long[] {seller.getId(), variant.getId()};
        });
        CountDownLatch reservationSaved = new CountDownLatch(1);
        CountDownLatch commitReservation = new CountDownLatch(1);
        CountDownLatch updateStarted = new CountDownLatch(1);
        AtomicReference<Throwable> updateFailure = new AtomicReference<>();

        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<?> reserveFuture = executor.submit(() -> new TransactionTemplate(transactionManager)
                    .executeWithoutResult(status -> {
                        Inventory inventory = inventoryRepository.findByVariantIdForUpdate(ids[1]).orElseThrow();
                        inventory.reserve(301L, 302L, 4);
                        inventoryRepository.saveAndFlush(inventory);
                        reservationSaved.countDown();
                        await(commitReservation);
                    }));

            try {
                assertTrue(reservationSaved.await(10, TimeUnit.SECONDS), "예약 트랜잭션이 재고 잠금을 획득해야 합니다.");
                Future<?> updateFuture = executor.submit(() -> {
                    updateStarted.countDown();
                    try {
                        updateInventoryUseCase.execute(new UpdateInventoryCommand(ids[0], ids[1], 3));
                    } catch (Throwable throwable) {
                        updateFailure.set(throwable);
                    }
                });

                try {
                    assertTrue(updateStarted.await(10, TimeUnit.SECONDS));
                    assertThrows(TimeoutException.class, () -> updateFuture.get(1, TimeUnit.SECONDS));
                } finally {
                    commitReservation.countDown();
                }

                reserveFuture.get(10, TimeUnit.SECONDS);
                updateFuture.get(10, TimeUnit.SECONDS);
            } finally {
                commitReservation.countDown();
                if (!reserveFuture.isDone()) {
                    reserveFuture.get(10, TimeUnit.SECONDS);
                }
            }

            // when
            int[] storedInventory = new TransactionTemplate(transactionManager).execute(status -> {
                Inventory inventory = inventoryRepository.findByVariantIdForUpdate(ids[1]).orElseThrow();
                return new int[] {inventory.getTotalQuantity(), inventory.getReservedQuantity()};
            });

            // then
            assertEquals(10, storedInventory[0],
                    "예약량보다 작은 총 재고가 저장되었습니다. reserved=" + storedInventory[1]);
            assertTrue(updateFailure.get() instanceof BusinessException);
            assertEquals(InventoryErrorCode.ALLOCATED_QUANTITY_EXCEEDED,
                    ((BusinessException) updateFailure.get()).getErrorCode());
            assertEquals(4, storedInventory[1]);
        } finally {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                inventoryRepository.findByVariantId(ids[1]).ifPresent(inventoryRepository::delete);
                productRepository.findByVariantId(ids[1]).ifPresent(productRepository::delete);
                userRepository.deleteById(ids[0]);
            });
        }
    }

    private void await(final CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("예약 커밋 허용을 기다리는 시간이 초과되었습니다.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError("예약 트랜잭션이 중단되었습니다.", exception);
        }
    }
}
