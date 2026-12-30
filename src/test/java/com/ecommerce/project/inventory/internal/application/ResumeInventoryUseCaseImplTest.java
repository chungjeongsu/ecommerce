package com.ecommerce.project.inventory.internal.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.internal.application.command.ResumeInventoryCommand;
import com.ecommerce.project.inventory.internal.domain.Inventory;
import com.ecommerce.project.inventory.internal.domain.InventoryStatus;
import com.ecommerce.project.inventory.internal.exception.InventoryErrorCode;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.product.api.LockProductVariantsApi;
import com.ecommerce.project.product.api.request.LockProductVariantsReq;
import com.ecommerce.project.product.api.response.LockProductVariantsRes;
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
class ResumeInventoryUseCaseImplTest {
    @Mock InventoryRepository repository;
    @Mock AuthorizeSellerApi authorizeSellerApi;
    @Mock LockProductVariantsApi variantApi;
    @InjectMocks ResumeInventoryUseCaseImpl useCase;

    @Test @DisplayName("종료된 재고를 수량과 예약 이력을 유지하여 재개한다")
    void resumes_with_history() {
        // given
        Inventory inventory = Inventory.of(2L, 10);
        inventory.resume();
        var confirmed = inventory.reserve(3L, 4L, 2);
        var released = inventory.reserve(5L, 6L, 1);
        inventory.confirmReservation(confirmed);
        inventory.releaseReservation(released);
        inventory.startClosingAndCloseIfFinished();
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(variantApi.execute(new LockProductVariantsReq(java.util.List.of(2L)))).thenReturn(new LockProductVariantsRes(java.util.List.of(new LockProductVariantsRes.VariantInfo(2L, 10L, 1L, false, false, 100, "Item", java.util.List.of()))));
        when(repository.findByVariantIdForUpdate(2L)).thenReturn(Optional.of(inventory));
        when(repository.saveAndFlush(inventory)).thenReturn(inventory);
        var confirmedStatus = confirmed.getStatus();
        int confirmedQuantity = confirmed.getQuantity();
        var releasedStatus = released.getStatus();
        int releasedQuantity = released.getQuantity();
        // when
        var result = useCase.execute(new ResumeInventoryCommand(1L, 2L));
        // then
        assertEquals(InventoryStatus.ACTIVE, result.status());
        assertEquals(10, result.totalQuantity());
        assertEquals(8, inventory.getAvailableQuantity());
        assertEquals(2, inventory.getReservations().size());
        assertTrue(inventory.hasReservationForOrder(3L));
        assertTrue(inventory.hasReservationForOrder(5L));
        assertEquals(confirmedStatus, confirmed.getStatus());
        assertEquals(confirmedQuantity, confirmed.getQuantity());
        assertEquals(releasedStatus, released.getStatus());
        assertEquals(releasedQuantity, released.getQuantity());
    }

    @Test @DisplayName("중지된 Variant의 재고는 재개할 수 없다")
    void rejects_stopped_variant() {
        // given
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(variantApi.execute(new LockProductVariantsReq(java.util.List.of(2L)))).thenReturn(new LockProductVariantsRes(java.util.List.of(new LockProductVariantsRes.VariantInfo(2L, 10L, 1L, false, true, 100, "Item", java.util.List.of()))));
        // when & then
        var error = assertThrows(BusinessException.class, () -> useCase.execute(new ResumeInventoryCommand(1L, 2L)));
        assertEquals(InventoryErrorCode.VARIANT_NOT_ACTIVE, error.getErrorCode());
        verifyNoInteractions(repository);
    }

    @Test @DisplayName("마감 중인 재고는 재개할 수 없다")
    void rejects_closing() {
        // given
        Inventory inventory = Inventory.of(2L, 10);
        inventory.resume();
        inventory.startClosing();
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(variantApi.execute(new LockProductVariantsReq(java.util.List.of(2L)))).thenReturn(new LockProductVariantsRes(java.util.List.of(new LockProductVariantsRes.VariantInfo(2L, 10L, 1L, false, false, 100, "Item", java.util.List.of()))));
        when(repository.findByVariantIdForUpdate(2L)).thenReturn(Optional.of(inventory));
        // when & then
        var error = assertThrows(BusinessException.class, () -> useCase.execute(new ResumeInventoryCommand(1L, 2L)));
        assertEquals(InventoryErrorCode.INVENTORY_NOT_CLOSED, error.getErrorCode());
        assertEquals(InventoryStatus.CLOSING, inventory.getStatus());
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {0, 1, 2, 3, 4})
    @DisplayName("판매 재개는 권한·소유권·상품 삭제·재고 없음·ACTIVE를 각각 거절한다")
    void rejectsInvalidResume(int scenario) {
        // given
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L)))
                .thenReturn(new AuthorizeSellerRes(scenario != 0));
        if (scenario > 0) {
            when(variantApi.execute(new LockProductVariantsReq(java.util.List.of(2L))))
                    .thenReturn(new LockProductVariantsRes(java.util.List.of(new LockProductVariantsRes.VariantInfo(
                            2L, 10L, scenario == 1 ? 9L : 1L, scenario == 2, false, 100, "Item", java.util.List.of()))));
        }
        if (scenario == 3) when(repository.findByVariantIdForUpdate(2L)).thenReturn(Optional.empty());
        if (scenario == 4) when(repository.findByVariantIdForUpdate(2L))
                .thenReturn(Optional.of(Inventory.of(2L, 10, InventoryStatus.ACTIVE)));
        // when & then
        var error = assertThrows(BusinessException.class, () -> useCase.execute(new ResumeInventoryCommand(1L, 2L)));
        assertEquals(switch (scenario) {
            case 0 -> InventoryErrorCode.SELLER_NOT_AUTHORIZED;
            case 1 -> InventoryErrorCode.VARIANT_OWNER_MISMATCH;
            case 2 -> InventoryErrorCode.VARIANT_NOT_ACTIVE;
            case 3 -> InventoryErrorCode.INVENTORY_NOT_FOUND;
            default -> InventoryErrorCode.INVENTORY_NOT_CLOSED;
        }, error.getErrorCode());
        verify(repository, never()).saveAndFlush(any());
    }

}
