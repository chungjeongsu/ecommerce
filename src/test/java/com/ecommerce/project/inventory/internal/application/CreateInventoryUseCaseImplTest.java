package com.ecommerce.project.inventory.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.inventory.internal.application.command.CreateInventoryCommand;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CreateInventoryUseCaseImplTest {
    @Mock InventoryRepository inventoryRepository;
    @Mock AuthorizeSellerApi authorizeSellerApi;
    @Mock LockProductVariantsApi lockProductVariantsApi;
    @InjectMocks CreateInventoryUseCaseImpl useCase;

    @Test
    @DisplayName("활성 Variant의 재고를 종료 상태로 생성한다")
    void creates_closed_inventory() {
        // given
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(lockProductVariantsApi.execute(new LockProductVariantsReq(java.util.List.of(2L))))
                .thenReturn(new LockProductVariantsRes(java.util.List.of(new LockProductVariantsRes.VariantInfo(2L, 10L, 1L, false, false, 100, "Item", java.util.List.of()))));
        when(inventoryRepository.findByVariantId(2L)).thenReturn(Optional.empty());
        when(inventoryRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        // when
        var result = useCase.execute(new CreateInventoryCommand(1L, 2L, 10));

        // then
        assertEquals(10, result.totalQuantity());
        assertEquals(InventoryStatus.CLOSED, result.status());
    }

    @Test
    @DisplayName("삭제된 Variant의 재고 생성은 거절한다")
    void rejects_deleted_variant() {
        // given
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(lockProductVariantsApi.execute(new LockProductVariantsReq(java.util.List.of(2L))))
                .thenReturn(new LockProductVariantsRes(java.util.List.of(new LockProductVariantsRes.VariantInfo(2L, 10L, 1L, false, true, 100, "Item", java.util.List.of()))));
        // when & then
        assertThrows(BusinessException.class, () -> useCase.execute(new CreateInventoryCommand(1L, 2L, 0)));
    }

    @Test
    @DisplayName("기존 Variant 재고가 있으면 중복 오류를 반환한다")
    void rejects_duplicate_inventory() {
        // given
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(lockProductVariantsApi.execute(new LockProductVariantsReq(java.util.List.of(2L))))
                .thenReturn(new LockProductVariantsRes(java.util.List.of(new LockProductVariantsRes.VariantInfo(2L, 10L, 1L, false, false, 100, "Item", java.util.List.of()))));
        when(inventoryRepository.findByVariantId(2L)).thenReturn(Optional.of(Inventory.of(2L, 3)));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new CreateInventoryCommand(1L, 2L, 10)));
        assertEquals(InventoryErrorCode.INVENTORY_ALREADY_EXISTS, error.getErrorCode());
        verify(inventoryRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("권한 없는 판매자는 재고를 생성할 수 없다")
    void rejects_unauthorized_seller() {
        // given
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(false));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new CreateInventoryCommand(1L, 2L, 10)));
        assertEquals(InventoryErrorCode.SELLER_NOT_AUTHORIZED, error.getErrorCode());
        verify(lockProductVariantsApi, never()).execute(any());
    }

    @Test
    @DisplayName("다른 판매자의 Variant에는 재고를 생성할 수 없다")
    void rejects_other_sellers_variant() {
        // given
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(lockProductVariantsApi.execute(new LockProductVariantsReq(java.util.List.of(2L))))
                .thenReturn(new LockProductVariantsRes(java.util.List.of(new LockProductVariantsRes.VariantInfo(2L, 10L, 3L, false, false, 100, "Item", java.util.List.of()))));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new CreateInventoryCommand(1L, 2L, 10)));
        assertEquals(InventoryErrorCode.VARIANT_OWNER_MISMATCH, error.getErrorCode());
        verify(inventoryRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("동시 생성 경합의 Variant 고유 제약 위반은 중복 오류로 반환한다")
    void maps_unique_violation_to_duplicate_error() {
        // given
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(lockProductVariantsApi.execute(new LockProductVariantsReq(java.util.List.of(2L))))
                .thenReturn(new LockProductVariantsRes(java.util.List.of(new LockProductVariantsRes.VariantInfo(2L, 10L, 1L, false, false, 100, "Item", java.util.List.of()))));
        when(inventoryRepository.findByVariantId(2L)).thenReturn(Optional.empty());
        when(inventoryRepository.saveAndFlush(any())).thenThrow(
                new DataIntegrityViolationException("Duplicate entry for key 'uk_inventory_variant'"));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new CreateInventoryCommand(1L, 2L, 10)));
        assertEquals(InventoryErrorCode.INVENTORY_ALREADY_EXISTS, error.getErrorCode());
    }
    @Test
    @DisplayName("삭제된 Product는 저장소 조회 없이 재고 생성을 거절한다")
    void rejects_deleted_product_before_inventory_access() {
        // given
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(lockProductVariantsApi.execute(new LockProductVariantsReq(java.util.List.of(2L))))
                .thenReturn(new LockProductVariantsRes(java.util.List.of(new LockProductVariantsRes.VariantInfo(
                        2L, 10L, 1L, true, false, 100, "Item", java.util.List.of()))));
        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new CreateInventoryCommand(1L, 2L, 10)));
        assertEquals(InventoryErrorCode.VARIANT_NOT_ACTIVE, error.getErrorCode());
        org.mockito.Mockito.verifyNoInteractions(inventoryRepository);
    }

    @Test
    @DisplayName("수량 0도 종료 상태로 등록한다")
    void creates_zero_quantity_closed_inventory() {
        // given
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(lockProductVariantsApi.execute(new LockProductVariantsReq(java.util.List.of(2L))))
                .thenReturn(new LockProductVariantsRes(java.util.List.of(new LockProductVariantsRes.VariantInfo(
                        2L, 10L, 1L, false, false, 100, "Item", java.util.List.of()))));
        when(inventoryRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        // when
        var result = useCase.execute(new CreateInventoryCommand(1L, 2L, 0));
        // then
        assertEquals(0, result.totalQuantity());
        assertEquals(InventoryStatus.CLOSED, result.status());
    }

}
