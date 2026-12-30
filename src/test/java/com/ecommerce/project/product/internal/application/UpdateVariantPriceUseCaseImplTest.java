package com.ecommerce.project.product.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.UpdateVariantPriceCommand;
import com.ecommerce.project.product.internal.application.result.UpdateVariantPriceResult;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import org.springframework.test.util.ReflectionTestUtils;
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
class UpdateVariantPriceUseCaseImplTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private AuthorizeSellerApi authorizeSellerApi;

    @Mock
    private Product product;

    @Mock
    private Variant variant;

    @InjectMocks
    private UpdateVariantPriceUseCaseImpl useCase;

    @Test
    @DisplayName("상품 소유자가 Variant 가격을 변경하고 저장한다")
    void updates_variant_price() {
        // given
        UpdateVariantPriceCommand command = new UpdateVariantPriceCommand(1L, 10L, 12000);
        authorizeSeller();
        when(productRepository.findByVariantIdForChange(10L)).thenReturn(Optional.of(product));
        when(product.getSellerId()).thenReturn(1L);
        when(product.getVariants()).thenReturn(List.of(variant));
        when(variant.getId()).thenReturn(10L);
        when(variant.getPrice()).thenReturn(12000);
        when(variant.getStatus()).thenReturn(VariantStatus.ACTIVE);

        // when
        UpdateVariantPriceResult result = useCase.execute(command);

        // then
        verify(product).changeVariantPrice(variant, 12000);
        verify(productRepository).saveAndFlush(product);
        assertEquals(10L, result.variantId());
        assertEquals(12000, result.price());
        assertEquals(VariantStatus.ACTIVE, result.status());
    }

    @Test
    @DisplayName("Variant가 없으면 가격을 변경할 수 없다")
    void rejects_missing_variant() {
        // given
        UpdateVariantPriceCommand command = new UpdateVariantPriceCommand(1L, 10L, 12000);
        authorizeSeller();
        when(productRepository.findByVariantIdForChange(10L)).thenReturn(Optional.empty());

        // when & then
        assertProductError(ProductErrorCode.VARIANT_NOT_FOUND, () -> useCase.execute(command));
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("상품에 속하지 않은 Variant ID이면 가격을 변경할 수 없다")
    void rejects_variant_not_in_product() {
        // given
        UpdateVariantPriceCommand command = new UpdateVariantPriceCommand(1L, 10L, 12000);
        authorizeSeller();
        when(productRepository.findByVariantIdForChange(10L)).thenReturn(Optional.of(product));
        when(product.getSellerId()).thenReturn(1L);
        when(product.getVariants()).thenReturn(List.of());

        // when & then
        assertProductError(ProductErrorCode.VARIANT_NOT_FOUND, () -> useCase.execute(command));
    }

    @Test
    @DisplayName("활성 판매자가 아니면 Variant 가격을 변경할 수 없다")
    void rejects_unauthorized_seller() {
        // given
        UpdateVariantPriceCommand command = new UpdateVariantPriceCommand(1L, 10L, 12000);
        when(authorizeSellerApi.execute(any(AuthorizeSellerReq.class)))
                .thenReturn(new AuthorizeSellerRes(false));

        // when & then
        assertProductError(ProductErrorCode.SELLER_NOT_AUTHORIZED, () -> useCase.execute(command));
        verify(productRepository, never()).findByVariantIdForChange(any());
    }

    @Test
    @DisplayName("상품 소유자가 아니면 Variant 가격을 변경할 수 없다")
    void rejects_non_owner() {
        // given
        UpdateVariantPriceCommand command = new UpdateVariantPriceCommand(1L, 10L, 12000);
        authorizeSeller();
        when(productRepository.findByVariantIdForChange(10L)).thenReturn(Optional.of(product));
        when(product.getSellerId()).thenReturn(2L);

        // when & then
        assertProductError(ProductErrorCode.PRODUCT_OWNER_MISMATCH, () -> useCase.execute(command));
        verify(product, never()).changeVariantPrice(any(), eq(12000));
    }

    @Test
    @DisplayName("Variant 가격 변경 요청의 필수 값이 없으면 거부한다")
    void rejects_invalid_command() {
        // when & then
        assertProductError(
                ProductErrorCode.INVALID_VARIANT_PRICE_UPDATE_REQUEST,
                () -> useCase.execute(new UpdateVariantPriceCommand(null, 10L, 12000))
        );
        assertProductError(
                ProductErrorCode.INVALID_VARIANT_PRICE_UPDATE_REQUEST,
                () -> useCase.execute(new UpdateVariantPriceCommand(1L, null, 12000))
        );
        assertProductError(
                ProductErrorCode.INVALID_VARIANT_PRICE_UPDATE_REQUEST,
                () -> useCase.execute(new UpdateVariantPriceCommand(1L, 10L, null))
        );
        verify(authorizeSellerApi, never()).execute(any(AuthorizeSellerReq.class));
    }

    @Test
    @DisplayName("삭제 상품 하위 Variant 가격 변경은 루트 잠금 조회 후 거절하고 정보와 가격을 보존한다")
    void rejects_deleted_product_without_changes() {
        // given
        Product existingProduct = Product.of(1L, "기존 상품", "기존 설명");
        Variant existingVariant = existingProduct.addVariant(10000, List.of());
        ReflectionTestUtils.setField(existingVariant, "id", 10L);
        existingProduct.delete();
        UpdateVariantPriceCommand command = new UpdateVariantPriceCommand(1L, 10L, 12000);
        authorizeSeller();
        when(productRepository.findByVariantIdForChange(10L)).thenReturn(Optional.of(existingProduct));

        // when & then
        assertProductError(ProductErrorCode.PRODUCT_DELETED, () -> useCase.execute(command));
        verify(productRepository).findByVariantIdForChange(10L);
        verify(productRepository, never()).saveAndFlush(any());
        verify(productRepository, never()).save(any());
        assertEquals(ProductStatus.DELETED, existingProduct.getStatus());
        assertEquals("기존 상품", existingProduct.getName());
        assertEquals("기존 설명", existingProduct.getDescription());
        assertEquals(VariantStatus.ACTIVE, existingVariant.getStatus());
        assertEquals(10000, existingVariant.getPrice());
    }

    @Test
    @DisplayName("삭제 Variant 가격 변경은 루트 잠금 조회 후 거절하고 정보와 가격을 보존한다")
    void rejects_deleted_variant_without_changes() {
        // given
        Product existingProduct = Product.of(1L, "기존 상품", "기존 설명");
        Variant existingVariant = existingProduct.addVariant(10000, List.of());
        ReflectionTestUtils.setField(existingVariant, "id", 10L);
        existingProduct.deleteVariant(existingVariant);
        UpdateVariantPriceCommand command = new UpdateVariantPriceCommand(1L, 10L, 12000);
        authorizeSeller();
        when(productRepository.findByVariantIdForChange(10L)).thenReturn(Optional.of(existingProduct));

        // when & then
        assertProductError(ProductErrorCode.VARIANT_DELETED, () -> useCase.execute(command));
        verify(productRepository).findByVariantIdForChange(10L);
        verify(productRepository, never()).saveAndFlush(any());
        verify(productRepository, never()).save(any());
        assertEquals(ProductStatus.ACTIVE, existingProduct.getStatus());
        assertEquals("기존 상품", existingProduct.getName());
        assertEquals("기존 설명", existingProduct.getDescription());
        assertEquals(VariantStatus.DELETED, existingVariant.getStatus());
        assertEquals(10000, existingVariant.getPrice());
    }

    private void authorizeSeller() {
        when(authorizeSellerApi.execute(any(AuthorizeSellerReq.class)))
                .thenReturn(new AuthorizeSellerRes(true));
    }

    private void assertProductError(
            final ProductErrorCode errorCode,
            final org.junit.jupiter.api.function.Executable executable
    ) {
        BusinessException exception = assertThrows(BusinessException.class, executable);
        assertEquals(errorCode, exception.getErrorCode());
    }
}
