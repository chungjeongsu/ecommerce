package com.ecommerce.project.inventory.internal.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.internal.application.command.CloseInventoryCommand;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.inventory.internal.exception.InventoryErrorCode;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.product.api.GetInventoryVariantApi;
import com.ecommerce.project.product.api.request.GetInventoryVariantReq;
import com.ecommerce.project.product.api.response.GetInventoryVariantRes;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import com.ecommerce.project.user.api.response.AuthorizeSellerRes;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CloseInventoryUseCaseImplTest {
    @Mock InventoryRepository repository;
    @Mock AuthorizeSellerApi authorizeSellerApi;
    @Mock GetInventoryVariantApi variantApi;
    @InjectMocks CloseInventoryUseCaseImpl useCase;

    @Test @DisplayName("예약이 남으면 마감 중으로 유지하고 마지막 예약 해제 후 종료한다")
    void closes_after_release() {
        // given
        Inventory inventory = Inventory.of(2L, 10);
        inventory.resume();
        var reservation = inventory.reserve(3L, 4L, 2);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(variantApi.execute(new GetInventoryVariantReq(2L))).thenReturn(new GetInventoryVariantRes(10L, 1L, false, false));
        when(repository.findByVariantIdForUpdate(2L)).thenReturn(Optional.of(inventory));
        when(repository.saveAndFlush(inventory)).thenReturn(inventory);
        // when
        var result = useCase.execute(new CloseInventoryCommand(1L, 2L));
        // then
        assertEquals(InventoryStatus.CLOSING, result.status());
        assertThrows(IllegalStateException.class, () -> inventory.reserve(5L, 6L, 1));
        inventory.releaseReservation(reservation);
        assertEquals(InventoryStatus.CLOSED, inventory.getStatus());
    }

    @Test @DisplayName("예약이 없으면 즉시 종료한다")
    void closes_immediately() {
        // given
        Inventory inventory = Inventory.of(2L, 10);
        inventory.resume();
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(variantApi.execute(new GetInventoryVariantReq(2L))).thenReturn(new GetInventoryVariantRes(10L, 1L, false, false));
        when(repository.findByVariantIdForUpdate(2L)).thenReturn(Optional.of(inventory));
        when(repository.saveAndFlush(inventory)).thenReturn(inventory);
        // when
        var result = useCase.execute(new CloseInventoryCommand(1L, 2L));
        // then
        assertEquals(InventoryStatus.CLOSED, result.status());
        assertEquals(10, result.totalQuantity());
    }

    @Test @DisplayName("권한이 없는 판매자의 마감 요청을 거부한다")
    void rejects_unauthorized() {
        // given
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(false));
        // when & then
        var error = assertThrows(BusinessException.class, () -> useCase.execute(new CloseInventoryCommand(1L, 2L)));
        assertEquals(InventoryErrorCode.SELLER_NOT_AUTHORIZED, error.getErrorCode());
        verifyNoInteractions(repository);
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {0, 1, 2, 3})
    @DisplayName("수동 중지는 소유권 불일치·재고 없음·CLOSING·CLOSED를 오류로 반환한다")
    void rejectsInvalidManualClose(int scenario) {
        // given
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(variantApi.execute(new GetInventoryVariantReq(2L)))
                .thenReturn(new GetInventoryVariantRes(10L, scenario == 0 ? 9L : 1L, false, false));
        if (scenario == 1) when(repository.findByVariantIdForUpdate(2L)).thenReturn(Optional.empty());
        if (scenario > 1) when(repository.findByVariantIdForUpdate(2L)).thenReturn(Optional.of(
                Inventory.of(2L, 10, scenario == 2 ? InventoryStatus.CLOSING : InventoryStatus.CLOSED)));
        // when & then
        var error = assertThrows(BusinessException.class, () -> useCase.execute(new CloseInventoryCommand(1L, 2L)));
        assertEquals(scenario == 0 ? InventoryErrorCode.VARIANT_OWNER_MISMATCH : scenario == 1
                ? InventoryErrorCode.INVENTORY_NOT_FOUND : InventoryErrorCode.INVENTORY_NOT_ACTIVE, error.getErrorCode());
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("판매자 권한 확인 결과가 없으면 Variant 조회보다 먼저 마감을 거부한다")
    void rejectsMissingSellerAuthorizationBeforeVariantLookup() {
        // given
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(null);

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new CloseInventoryCommand(1L, 2L)));
        assertEquals(InventoryErrorCode.SELLER_NOT_AUTHORIZED, error.getErrorCode());
        verifyNoInteractions(variantApi, repository);
    }

    @Test
    @DisplayName("마감은 판매자 확인과 소유권 조회 후 재고를 잠그고 상태와 수량을 반환한다")
    void closesAfterAuthorizationAndOwnershipLookup() {
        // given
        Inventory inventory = Inventory.of(2L, 10);
        inventory.resume();
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(variantApi.execute(new GetInventoryVariantReq(2L)))
                .thenReturn(new GetInventoryVariantRes(10L, 1L, false, false));
        when(repository.findByVariantIdForUpdate(2L)).thenReturn(Optional.of(inventory));
        when(repository.saveAndFlush(inventory)).thenReturn(inventory);

        // when
        var result = useCase.execute(new CloseInventoryCommand(1L, 2L));

        // then
        var calls = inOrder(authorizeSellerApi, variantApi, repository);
        calls.verify(authorizeSellerApi).execute(new AuthorizeSellerReq(1L));
        calls.verify(variantApi).execute(new GetInventoryVariantReq(2L));
        calls.verify(repository).findByVariantIdForUpdate(2L);
        calls.verify(repository).saveAndFlush(inventory);
        assertEquals(inventory.getId(), result.inventoryId());
        assertEquals(10, result.totalQuantity());
        assertEquals(InventoryStatus.CLOSED, result.status());
    }
}
