package com.ecommerce.project.product.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.ChangeVariantStatusCommand;
import com.ecommerce.project.product.internal.application.result.ChangeVariantStatusResult;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.Variant;
import com.ecommerce.project.product.internal.domain.VariantStatus;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import com.ecommerce.project.user.api.response.AuthorizeSellerRes;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ChangeVariantStatusUseCaseImplTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private AuthorizeSellerApi authorizeSellerApi;

    @Mock
    private Product product;

    @Mock
    private Variant variant;

    @InjectMocks
    private ChangeVariantStatusUseCaseImpl useCase;

    @Test
    @DisplayName("STOPPED Variant를 ACTIVE로 변경하고 저장한다")
    void activates_variant() {
        // given
        ChangeVariantStatusCommand command = new ChangeVariantStatusCommand(1L, 10L, VariantStatus.ACTIVE);
        givenAuthorizedSeller();
        givenVariantBelongsToProduct(1L, 10L);
        when(variant.getStatus()).thenReturn(VariantStatus.ACTIVE);

        // when
        ChangeVariantStatusResult result = useCase.execute(command);

        // then
        verify(product).activateVariant(variant);
        verify(productRepository).saveAndFlush(product);
        assertEquals(10L, result.variantId());
        assertEquals(VariantStatus.ACTIVE, result.status());
    }

    @Test
    @DisplayName("ACTIVE Variant를 STOPPED로 변경하고 저장한다")
    void stops_variant() {
        // given
        ChangeVariantStatusCommand command = new ChangeVariantStatusCommand(1L, 10L, VariantStatus.STOPPED);
        givenAuthorizedSeller();
        givenVariantBelongsToProduct(1L, 10L);
        when(variant.getStatus()).thenReturn(VariantStatus.STOPPED);

        // when
        ChangeVariantStatusResult result = useCase.execute(command);

        // then
        verify(product).stopVariant(variant);
        verify(productRepository).saveAndFlush(product);
        assertEquals(VariantStatus.STOPPED, result.status());
    }

    @Test
    @DisplayName("Variant가 없으면 상태를 변경할 수 없다")
    void rejects_missing_variant() {
        // given
        ChangeVariantStatusCommand command = new ChangeVariantStatusCommand(1L, 10L, VariantStatus.ACTIVE);
        givenAuthorizedSeller();
        when(productRepository.findByVariantIdForChange(10L)).thenReturn(Optional.empty());

        // when & then
        assertProductError(ProductErrorCode.VARIANT_NOT_FOUND, () -> useCase.execute(command));
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("Product에 속하지 않는 Variant는 상태를 변경할 수 없다")
    void rejects_variant_not_in_product() {
        // given
        ChangeVariantStatusCommand command = new ChangeVariantStatusCommand(1L, 10L, VariantStatus.ACTIVE);
        givenAuthorizedSeller();
        when(productRepository.findByVariantIdForChange(10L)).thenReturn(Optional.of(product));
        when(product.getSellerId()).thenReturn(1L);
        when(product.getVariants()).thenReturn(List.of());

        // when & then
        assertProductError(ProductErrorCode.VARIANT_NOT_FOUND, () -> useCase.execute(command));
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("인증되지 않은 판매자는 Variant 상태를 변경할 수 없다")
    void rejects_unauthorized_seller() {
        // given
        ChangeVariantStatusCommand command = new ChangeVariantStatusCommand(1L, 10L, VariantStatus.ACTIVE);
        when(authorizeSellerApi.execute(any(AuthorizeSellerReq.class)))
                .thenReturn(new AuthorizeSellerRes(false));

        // when & then
        assertProductError(ProductErrorCode.SELLER_NOT_AUTHORIZED, () -> useCase.execute(command));
        verify(productRepository, never()).findByVariantIdForChange(any());
    }

    @Test
    @DisplayName("상품 소유자가 아니면 Variant 상태를 변경할 수 없다")
    void rejects_non_owner() {
        // given
        ChangeVariantStatusCommand command = new ChangeVariantStatusCommand(1L, 10L, VariantStatus.ACTIVE);
        givenAuthorizedSeller();
        when(productRepository.findByVariantIdForChange(10L)).thenReturn(Optional.of(product));
        when(product.getSellerId()).thenReturn(2L);

        // when & then
        assertProductError(ProductErrorCode.PRODUCT_OWNER_MISMATCH, () -> useCase.execute(command));
        verify(product, never()).activateVariant(any());
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("상태 변경 요청의 필수값이 없으면 거부한다")
    void rejects_invalid_command() {
        // when & then
        assertProductError(
                ProductErrorCode.INVALID_VARIANT_STATUS_CHANGE_REQUEST,
                () -> useCase.execute(null)
        );
        assertProductError(
                ProductErrorCode.INVALID_VARIANT_STATUS_CHANGE_REQUEST,
                () -> useCase.execute(new ChangeVariantStatusCommand(null, 10L, VariantStatus.ACTIVE))
        );
        assertProductError(
                ProductErrorCode.INVALID_VARIANT_STATUS_CHANGE_REQUEST,
                () -> useCase.execute(new ChangeVariantStatusCommand(1L, null, VariantStatus.ACTIVE))
        );
        assertProductError(
                ProductErrorCode.INVALID_VARIANT_STATUS_CHANGE_REQUEST,
                () -> useCase.execute(new ChangeVariantStatusCommand(1L, 10L, null))
        );
        verify(authorizeSellerApi, never()).execute(any(AuthorizeSellerReq.class));
    }

    @Test
    @DisplayName("도메인에서 허용하지 않는 상태 전환은 저장하지 않는다")
    void rejects_invalid_status_transition() {
        // given
        ChangeVariantStatusCommand command = new ChangeVariantStatusCommand(1L, 10L, VariantStatus.ACTIVE);
        givenAuthorizedSeller();
        givenVariantBelongsToProduct(1L, 10L);
        doThrow(new IllegalStateException()).when(product).activateVariant(variant);

        // when & then
        assertProductError(
                ProductErrorCode.INVALID_VARIANT_STATUS_CHANGE_REQUEST,
                () -> useCase.execute(command)
        );
        verify(productRepository, never()).saveAndFlush(any());
    }

    private void givenAuthorizedSeller() {
        when(authorizeSellerApi.execute(any(AuthorizeSellerReq.class)))
                .thenReturn(new AuthorizeSellerRes(true));
    }

    private void givenVariantBelongsToProduct(final Long sellerId, final Long variantId) {
        when(productRepository.findByVariantIdForChange(variantId)).thenReturn(Optional.of(product));
        when(product.getSellerId()).thenReturn(sellerId);
        when(product.getVariants()).thenReturn(List.of(variant));
        when(variant.getId()).thenReturn(variantId);
    }

    private void assertProductError(
            final ProductErrorCode errorCode,
            final org.junit.jupiter.api.function.Executable executable
    ) {
        BusinessException exception = assertThrows(BusinessException.class, executable);
        assertEquals(errorCode, exception.getErrorCode());
    }
}
