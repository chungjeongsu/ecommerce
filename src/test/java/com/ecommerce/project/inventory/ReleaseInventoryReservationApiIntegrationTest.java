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
@Import({com.ecommerce.project.inventory.internal.application.ReleaseInventoryReservationApiImpl.class, ConfirmInventoryReservationApiImpl.class, ReserveInventoryApiImpl.class, ReserveInventoryUseCaseImpl.class, UpdateInventoryUseCaseImpl.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ReleaseInventoryReservationApiIntegrationTest {
    @Autowired InventoryRepository repository;
    @Autowired ConfirmInventoryReservationApiImpl api;
    @Autowired com.ecommerce.project.inventory.api.ReleaseInventoryReservationApi releaseApi;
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
    @DisplayName("여러 재고의 예약을 해제하면 총 수량을 보존하고 마지막 예약의 마감을 완료한다")
    void releasesAllInventories() {
        // given
        var tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(s -> {
            Inventory first = Inventory.of(90601L, 10);
            first.resume();
            first.reserve(906L, 9061L, 3);
            first.startClosing();
            repository.saveAndFlush(first);
            Inventory second = Inventory.of(90602L, 8);
            second.resume();
            second.reserve(906L, 9062L, 2);
            repository.saveAndFlush(second);
        });
        try {
            // when
            var result = releaseApi.execute(new com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq(906L));
            // then
            assertEquals(2, result.releasedReservationCount());
            assertEquals(5, result.releasedQuantity());
            tx.executeWithoutResult(s -> {
                var inventories = repository.findAllByOrderIdForUpdateOrderById(906L);
                assertEquals(10, inventories.get(0).getTotalQuantity());
                assertEquals(10, inventories.get(0).getAvailableQuantity());
                assertEquals(0, inventories.get(0).getAllocatedQuantity());
                assertEquals(com.ecommerce.project.inventory.internal.domain.InventoryStatus.CLOSED, inventories.get(0).getStatus());
                assertEquals(8, inventories.get(1).getTotalQuantity());
                assertTrue(inventories.stream().allMatch(inv -> inv.getReservations().getFirst().getStatus() == InventoryReservationStatus.RELEASED));
            });
        } finally {
            tx.executeWithoutResult(s -> { repository.findByVariantId(90601L).ifPresent(repository::delete); repository.findByVariantId(90602L).ifPresent(repository::delete); });
        }
    }

    @Test
    @DisplayName("여러 재고 중 종료된 예약이 있으면 앞서 처리한 해제도 롤백된다")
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
            second.confirmReservation(reservation);
            repository.saveAndFlush(second);
        });
        try {
            // when & then
            assertThrows(BusinessException.class, () -> releaseApi.execute(new com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq(900L)));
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
    @DisplayName("공개 API로 해제된 예약은 경합하는 확정에서 최종 상태로 거부된다")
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
                releaseApi.execute(new com.ecommerce.project.inventory.api.request.ReleaseInventoryReservationReq(904L));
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


}
