package com.ecommerce.project.inventory;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.internal.application.UpdateInventoryUseCaseImpl;
import com.ecommerce.project.inventory.internal.application.usecase.UpdateInventoryUseCase;
import com.ecommerce.project.inventory.internal.application.command.UpdateInventoryCommand;
import com.ecommerce.project.product.api.GetInventoryVariantApi;
import com.ecommerce.project.product.api.response.GetInventoryVariantRes;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import com.ecommerce.project.user.api.response.AuthorizeSellerRes;
import com.ecommerce.project.inventory.api.request.ConfirmInventoryReservationReq;
import com.ecommerce.project.inventory.api.request.ReserveInventoryReq;
import com.ecommerce.project.inventory.internal.application.ReserveInventoryApiImpl;
import com.ecommerce.project.inventory.internal.application.ReserveInventoryUseCaseImpl;
import com.ecommerce.project.product.api.LockProductVariantsApi;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import com.ecommerce.project.inventory.internal.application.ConfirmInventoryReservationApiImpl;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryReservationStatus;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.support.MySqlDataJpaTest;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@MySqlDataJpaTest
@Import({ConfirmInventoryReservationApiImpl.class, ReserveInventoryApiImpl.class, ReserveInventoryUseCaseImpl.class, UpdateInventoryUseCaseImpl.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ConfirmInventoryReservationApiIntegrationTest {
    @Autowired InventoryRepository repository;
    @Autowired ConfirmInventoryReservationApiImpl api;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired ReserveInventoryApiImpl reserveApi;
    @MockitoBean LockProductVariantsApi orderableVariantApi;
    @MockitoBean AuthorizeSellerApi authorizeSellerApi;
    @MockitoBean GetInventoryVariantApi inventoryVariantApi;
    @Autowired UpdateInventoryUseCase updateUseCase;

    @org.junit.jupiter.api.BeforeEach
    void productsExist() {
        org.mockito.Mockito.when(orderableVariantApi.execute(org.mockito.ArgumentMatchers.any())).thenAnswer(call -> {
            com.ecommerce.project.product.api.request.LockProductVariantsReq req = call.getArgument(0);
            return new com.ecommerce.project.product.api.response.LockProductVariantsRes(req.variantIds().stream().map(id ->
                    new com.ecommerce.project.product.api.response.LockProductVariantsRes.VariantInfo(
                            id, 1L, 1L, false, false, 100, "Item", java.util.List.of())).toList());
        });
    }

    @Test
    @DisplayName("여러 재고 중 종료된 예약이 있으면 앞서 처리한 확정도 롤백된다")
    void rollsBackAllInventories() {
        // given
        var tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(s -> {
            Inventory first = Inventory.of(90001L, 10);
            first.resume();
            first.reserve(900L, 9001L, 3);
            repository.saveAndFlush(first);
            Inventory second = Inventory.of(90002L, 10);
            second.resume();
            var reservation = second.reserve(900L, 9002L, 2);
            second.releaseReservation(reservation);
            repository.saveAndFlush(second);
        });
        try {
            // when & then
            assertThrows(BusinessException.class, () -> api.execute(new ConfirmInventoryReservationReq(900L)));
            tx.executeWithoutResult(s -> {
                Inventory first = repository.findAllByVariantIdInForUpdateOrderById(List.of(90001L)).getFirst();
                assertEquals(10, first.getTotalQuantity());
                assertEquals(InventoryReservationStatus.RESERVED, first.getReservations().getFirst().getStatus());
            });
        } finally {
            tx.executeWithoutResult(s -> { repository.findByVariantId(90001L).ifPresent(repository::delete); repository.findByVariantId(90002L).ifPresent(repository::delete); });
        }
    }

    @Test
    @DisplayName("주문 잠금이 유지되는 동안 실제 예약 확정 API는 대기한다")
    void orderLockContendsWithVariantLocks() throws Exception {
        // given
        var tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(s -> {
            Inventory inventory = Inventory.of(90003L, 10);
            inventory.resume();
            inventory.reserve(901L, 9011L, 2);
            repository.saveAndFlush(inventory);
        });
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var owner = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(s -> {
                repository.findAllByOrderIdForUpdateOrderById(901L);
                locked.countDown();
                try { if (!release.await(10, TimeUnit.SECONDS)) throw new AssertionError(); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new AssertionError(e); }
            }));
            try {
                assertTrue(locked.await(10, TimeUnit.SECONDS));
                // when
                var contender = executor.submit(() -> api.execute(new ConfirmInventoryReservationReq(901L)));
                // then
                assertThrows(TimeoutException.class, () -> contender.get(500, TimeUnit.MILLISECONDS));
                release.countDown();
                owner.get(10, TimeUnit.SECONDS);
                contender.get(10, TimeUnit.SECONDS);
            } finally { release.countDown(); }
        } finally {
            tx.executeWithoutResult(s -> repository.findByVariantId(90003L).ifPresent(repository::delete));
        }
    }
    @Test
    @DisplayName("확정 트랜잭션이 재고를 잠그면 같은 재고의 공개 예약 API는 커밋까지 대기한다")
    void reserveWaitsForConfirmation() throws Exception {
        // given
        var tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(s -> {
            Inventory inventory = Inventory.of(90004L, 10);
            inventory.resume();
            inventory.reserve(902L, 9021L, 3);
            repository.saveAndFlush(inventory);
        });
        CountDownLatch confirmed = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var owner = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(s -> {
                api.execute(new ConfirmInventoryReservationReq(902L));
                confirmed.countDown();
                try { if (!release.await(10, TimeUnit.SECONDS)) throw new AssertionError(); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new AssertionError(e); }
            }));
            try {
                assertTrue(confirmed.await(10, TimeUnit.SECONDS));
                // when
                var contender = executor.submit(() -> reserveApi.execute(new ReserveInventoryReq(903L,
                        List.of(new ReserveInventoryReq.OrderItem(9031L, 90004L, 7)))));
                // then
                assertThrows(TimeoutException.class, () -> contender.get(500, TimeUnit.MILLISECONDS));
                release.countDown();
                owner.get(10, TimeUnit.SECONDS);
                assertTrue(contender.get(10, TimeUnit.SECONDS).reserved());
                tx.executeWithoutResult(s -> {
                    Inventory inventory = repository.findAllByVariantIdInForUpdateOrderById(List.of(90004L)).getFirst();
                    assertEquals(10, inventory.getTotalQuantity());
                    assertEquals(10, inventory.getAllocatedQuantity());
                    assertEquals(0, inventory.getAvailableQuantity());
                    assertEquals(7, inventory.getReservedQuantity());
                });
            } finally { release.countDown(); }
        } finally {
            tx.executeWithoutResult(s -> repository.findByVariantId(90004L).ifPresent(repository::delete));
        }
    }

    @Test
    @DisplayName("주문 잠금 아래 해제된 예약은 경합하는 확정에서 최종 상태로 거부된다")
    void releaseUnderOrderLockBlocksConfirmation() throws Exception {
        // given
        var tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(s -> {
            Inventory inventory = Inventory.of(90005L, 10);
            inventory.resume();
            inventory.reserve(904L, 9041L, 3);
            repository.saveAndFlush(inventory);
        });
        CountDownLatch released = new CountDownLatch(1);
        CountDownLatch commit = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var owner = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(s -> {
                Inventory inventory = repository.findAllByOrderIdForUpdateOrderById(904L).getFirst();
                inventory.releaseReservation(inventory.getReservations().getFirst());
                released.countDown();
                try { if (!commit.await(10, TimeUnit.SECONDS)) throw new AssertionError(); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new AssertionError(e); }
            }));
            try {
                assertTrue(released.await(10, TimeUnit.SECONDS));
                // when
                var contender = executor.submit(() -> api.execute(new ConfirmInventoryReservationReq(904L)));
                // then
                assertThrows(TimeoutException.class, () -> contender.get(500, TimeUnit.MILLISECONDS));
                commit.countDown();
                owner.get(10, TimeUnit.SECONDS);
                var error = assertThrows(java.util.concurrent.ExecutionException.class, () -> contender.get(10, TimeUnit.SECONDS));
                assertInstanceOf(BusinessException.class, error.getCause());
                tx.executeWithoutResult(s -> {
                    Inventory inventory = repository.findAllByOrderIdForUpdateOrderById(904L).getFirst();
                    assertEquals(10, inventory.getTotalQuantity());
                    assertEquals(InventoryReservationStatus.RELEASED, inventory.getReservations().getFirst().getStatus());
                });
            } finally { commit.countDown(); }
        } finally {
            tx.executeWithoutResult(s -> repository.findByVariantId(90005L).ifPresent(repository::delete));
        }
    }

    @Test
    @DisplayName("확정 트랜잭션이 재고를 잠그면 수량 변경은 커밋까지 대기한다")
    void quantityUpdateWaitsForConfirmation() throws Exception {
        // given
        var tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(s -> {
            Inventory inventory = Inventory.of(90006L, 10);
            inventory.resume();
            inventory.reserve(905L, 9051L, 3);
            repository.saveAndFlush(inventory);
        });
        when(authorizeSellerApi.execute(any())).thenReturn(new AuthorizeSellerRes(true));
        when(inventoryVariantApi.execute(any())).thenReturn(new GetInventoryVariantRes(10L, 1L, false, false));
        CountDownLatch confirmed = new CountDownLatch(1);
        CountDownLatch commit = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var owner = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(s -> {
                api.execute(new ConfirmInventoryReservationReq(905L));
                confirmed.countDown();
                try { if (!commit.await(10, TimeUnit.SECONDS)) throw new AssertionError(); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new AssertionError(e); }
            }));
            try {
                assertTrue(confirmed.await(10, TimeUnit.SECONDS));
                // when
                var contender = executor.submit(() -> updateUseCase.execute(new UpdateInventoryCommand(1L, 90006L, 12)));
                // then
                assertThrows(TimeoutException.class, () -> contender.get(500, TimeUnit.MILLISECONDS));
                commit.countDown();
                owner.get(10, TimeUnit.SECONDS);
                assertEquals(12, contender.get(10, TimeUnit.SECONDS).totalQuantity());
                tx.executeWithoutResult(s -> {
                    Inventory inventory = repository.findAllByVariantIdInForUpdateOrderById(List.of(90006L)).getFirst();
                    assertEquals(12, inventory.getTotalQuantity());
                    assertEquals(0, inventory.getReservedQuantity());
                    assertEquals(InventoryReservationStatus.CONFIRMED, inventory.getReservations().getFirst().getStatus());
                });
            } finally { commit.countDown(); }
        } finally {
            tx.executeWithoutResult(s -> repository.findByVariantId(90006L).ifPresent(repository::delete));
        }
    }

}
