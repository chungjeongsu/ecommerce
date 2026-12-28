package com.ecommerce.project.product.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.ChangeProductStatusCommand;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.ProductStatus;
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
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ChangeProductStatusUseCaseImplTest {
    @Mock private ProductRepository productRepository;
    @Mock private AuthorizeSellerApi authorizeSellerApi;
    @InjectMocks private ChangeProductStatusUseCaseImpl useCase;

    @Test
    @DisplayName("ACTIVE Variant가 있으면 상품 판매를 재개한다")
    void resumes_product_with_active_variant() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        var variant = product.addVariant(10000, List.of());
        product.activateVariant(variant);
        ReflectionTestUtils.setField(product, "id", 10L);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));
        when(productRepository.saveAndFlush(product)).thenReturn(product);

        // when
        var result = useCase.execute(new ChangeProductStatusCommand(1L, 10L, ProductStatus.ON_SALE));

        // then
        assertEquals(ProductStatus.ON_SALE, result.status());
        verify(productRepository).saveAndFlush(product);
    }

    @Test
    @DisplayName("ACTIVE Variant가 없으면 상품 판매를 재개할 수 없다")
    void rejects_resume_without_active_variant() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new ChangeProductStatusCommand(1L, 10L, ProductStatus.ON_SALE)));
        assertEquals(ProductErrorCode.PRODUCT_STATUS_CHANGE_CONFLICT, error.getErrorCode());
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("상품 소유자가 아니면 상태를 바꾸지 않는다")
    void rejects_non_owner() {
        // given
        Product product = Product.of(2L, "노트북 거치대", null);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new ChangeProductStatusCommand(1L, 10L, ProductStatus.STOPPED)));
        assertEquals(ProductErrorCode.PRODUCT_OWNER_MISMATCH, error.getErrorCode());
        verify(productRepository, never()).saveAndFlush(any());
    }
}
