package com.ecommerce.project.product.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.UpdateProductCommand;
import com.ecommerce.project.product.internal.application.result.UpdateProductResult;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import com.ecommerce.project.user.api.response.AuthorizeSellerRes;
import java.util.List;
import java.util.Optional;
import com.ecommerce.project.product.internal.domain.Variant;
import com.ecommerce.project.product.internal.domain.VariantStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openapitools.jackson.nullable.JsonNullable;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class UpdateProductUseCaseImplTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private AuthorizeSellerApi authorizeSellerApi;

    @InjectMocks
    private UpdateProductUseCaseImpl useCase;

    @Test
    @DisplayName("상품명만 수정하고 기존 설명을 유지한다")
    void updates_name_only() {
        // given
        Product product = Product.of(1L, "기존 상품", "기존 설명");
        UpdateProductCommand command = new UpdateProductCommand(
                1L, 10L, JsonNullable.of("새 상품"), JsonNullable.undefined());
        authorizeSeller();
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));
        when(productRepository.existsBySellerIdAndNameAndIdNot(any(), any(), any())).thenReturn(false);

        // when
        UpdateProductResult result = useCase.execute(command);

        // then
        assertEquals("새 상품", result.name());
        assertEquals("기존 설명", result.description());
        verify(productRepository).saveAndFlush(product);
    }

    @Test
    @DisplayName("상품 설명만 수정하고 기존 상품명을 유지한다")
    void updates_description_only() {
        // given
        Product product = Product.of(1L, "기존 상품", "기존 설명");
        UpdateProductCommand command = new UpdateProductCommand(
                1L, 10L, JsonNullable.undefined(), JsonNullable.of("새 설명"));
        authorizeSeller();
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));

        // when
        UpdateProductResult result = useCase.execute(command);

        // then
        assertEquals("기존 상품", result.name());
        assertEquals("새 설명", result.description());
        verify(productRepository, never()).existsBySellerIdAndNameAndIdNot(any(), any(), any());
    }

    @Test
    @DisplayName("명시적인 null 설명으로 상품 설명을 삭제한다")
    void clears_description_with_explicit_null() {
        // given
        Product product = Product.of(1L, "기존 상품", "기존 설명");
        UpdateProductCommand command = new UpdateProductCommand(
                1L, 10L, JsonNullable.undefined(), JsonNullable.ofNull());
        authorizeSeller();
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));

        // when
        UpdateProductResult result = useCase.execute(command);

        // then
        assertEquals(null, result.description());
        verify(productRepository).saveAndFlush(product);
    }

    @Test
    @DisplayName("상품명과 설명을 모두 생략하면 수정할 수 없다")
    void rejects_empty_patch() {
        // given
        UpdateProductCommand command = new UpdateProductCommand(
                1L, 10L, JsonNullable.undefined(), JsonNullable.undefined());

        // when & then
        assertProductError(ProductErrorCode.INVALID_UPDATE_REQUEST, () -> useCase.execute(command));
        verify(authorizeSellerApi, never()).execute(any(AuthorizeSellerReq.class));
    }

    @Test
    @DisplayName("상품명이 명시적인 null이면 수정할 수 없다")
    void rejects_null_name() {
        // given
        UpdateProductCommand command = new UpdateProductCommand(
                1L, 10L, JsonNullable.ofNull(), JsonNullable.undefined());

        // when & then
        assertProductError(ProductErrorCode.INVALID_UPDATE_REQUEST, () -> useCase.execute(command));
    }

    @Test
    @DisplayName("상품 ID가 유효하지 않으면 수정할 수 없다")
    void rejects_invalid_id() {
        // given
        UpdateProductCommand command = new UpdateProductCommand(
                0L, 10L, JsonNullable.of("새 상품"), JsonNullable.undefined());

        // when & then
        assertProductError(ProductErrorCode.INVALID_UPDATE_REQUEST, () -> useCase.execute(command));
    }

    @Test
    @DisplayName("상품명이 공백이면 도메인 검증 예외가 발생하고 저장하지 않는다")
    void rejects_blank_name_without_saving() {
        // given
        Product product = Product.of(1L, "기존 상품", null);
        UpdateProductCommand command = new UpdateProductCommand(
                1L, 10L, JsonNullable.of("   "), JsonNullable.undefined());
        authorizeSeller();
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));
        when(productRepository.existsBySellerIdAndNameAndIdNot(any(), any(), any())).thenReturn(false);

        // when & then
        assertThrows(IllegalArgumentException.class, () -> useCase.execute(command));
        verify(productRepository, never()).saveAndFlush(any());
        assertEquals("기존 상품", product.getName());
    }

    @Test
    @DisplayName("활성 판매자가 아니면 상품을 수정할 수 없다")
    void rejects_unauthorized_seller() {
        // given
        UpdateProductCommand command = new UpdateProductCommand(
                1L, 10L, JsonNullable.of("새 상품"), JsonNullable.undefined());
        when(authorizeSellerApi.execute(any(AuthorizeSellerReq.class)))
                .thenReturn(new AuthorizeSellerRes(false));

        // when & then
        assertProductError(ProductErrorCode.SELLER_NOT_AUTHORIZED, () -> useCase.execute(command));
        verify(productRepository, never()).findForChange(any());
    }

    @Test
    @DisplayName("상품이 없으면 수정할 수 없다")
    void rejects_missing_product() {
        // given
        UpdateProductCommand command = new UpdateProductCommand(
                1L, 10L, JsonNullable.of("새 상품"), JsonNullable.undefined());
        authorizeSeller();
        when(productRepository.findForChange(10L)).thenReturn(Optional.empty());

        // when & then
        assertProductError(ProductErrorCode.PRODUCT_NOT_FOUND, () -> useCase.execute(command));
    }

    @Test
    @DisplayName("상품 소유자가 아니면 수정할 수 없다")
    void rejects_non_owner() {
        // given
        Product product = Product.of(2L, "기존 상품", null);
        UpdateProductCommand command = new UpdateProductCommand(
                1L, 10L, JsonNullable.of("새 상품"), JsonNullable.undefined());
        authorizeSeller();
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));

        // when & then
        assertProductError(ProductErrorCode.PRODUCT_OWNER_MISMATCH, () -> useCase.execute(command));
    }

    @Test
    @DisplayName("현재 상품과 같은 상품명을 다시 전달할 수 있다")
    void accepts_same_name_for_current_product() {
        // given
        Product product = Product.of(1L, "기존 상품", null);
        UpdateProductCommand command = new UpdateProductCommand(
                1L, 10L, JsonNullable.of("기존 상품"), JsonNullable.undefined());
        authorizeSeller();
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));
        when(productRepository.existsBySellerIdAndNameAndIdNot(any(), eq("기존 상품"), any()))
                .thenReturn(false);

        // when
        useCase.execute(command);

        // then
        verify(productRepository).saveAndFlush(product);
    }

    @Test
    @DisplayName("다른 상품과 상품명이 중복되면 수정할 수 없다")
    void rejects_duplicated_name() {
        // given
        Product product = Product.of(1L, "기존 상품", null);
        UpdateProductCommand command = new UpdateProductCommand(
                1L, 10L, JsonNullable.of("중복 상품"), JsonNullable.undefined());
        authorizeSeller();
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));
        when(productRepository.existsBySellerIdAndNameAndIdNot(any(), eq("중복 상품"), any()))
                .thenReturn(true);

        // when & then
        assertProductError(ProductErrorCode.PRODUCT_NAME_DUPLICATED, () -> useCase.execute(command));
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("DB 상품명 제약 충돌은 상품명 중복 오류로 변환한다")
    void converts_database_duplicate_to_product_name_error() {
        // given
        Product product = Product.of(1L, "기존 상품", null);
        UpdateProductCommand command = new UpdateProductCommand(
                1L, 10L, JsonNullable.of("새 상품"), JsonNullable.undefined());
        authorizeSeller();
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));
        when(productRepository.existsBySellerIdAndNameAndIdNot(any(), any(), any())).thenReturn(false);
        doThrow(new DataIntegrityViolationException("uk_product_seller_name duplicate"))
                .when(productRepository).saveAndFlush(product);

        // when & then
        assertProductError(ProductErrorCode.PRODUCT_NAME_DUPLICATED, () -> useCase.execute(command));
    }

    @Test
    @DisplayName("삭제 상품은 루트 잠금 조회 후 정보 변경을 거절하고 기존 상태와 가격을 보존한다")
    void rejects_deleted_product_without_changes() {
        // given
        Product product = Product.of(1L, "기존 상품", "기존 설명");
        Variant variant = product.addVariant(10000, List.of());
        product.delete();
        UpdateProductCommand command = new UpdateProductCommand(
                1L, 10L, JsonNullable.of("새 상품"), JsonNullable.of("새 설명"));
        authorizeSeller();
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));

        // when & then
        assertProductError(ProductErrorCode.PRODUCT_DELETED, () -> useCase.execute(command));
        verify(productRepository).findForChange(10L);
        verify(productRepository, never()).saveAndFlush(any());
        verify(productRepository, never()).save(any());
        assertEquals(ProductStatus.DELETED, product.getStatus());
        assertEquals("기존 상품", product.getName());
        assertEquals("기존 설명", product.getDescription());
        assertEquals(VariantStatus.ACTIVE, variant.getStatus());
        assertEquals(10000, variant.getPrice());
    }

    private void authorizeSeller() {
        when(authorizeSellerApi.execute(any(AuthorizeSellerReq.class)))
                .thenReturn(new AuthorizeSellerRes(true));
    }

    private void assertProductError(
            final ProductErrorCode errorCode,
            final Executable executable
    ) {
        BusinessException exception = assertThrows(BusinessException.class, executable);
        assertEquals(errorCode, exception.getErrorCode());
    }

}
