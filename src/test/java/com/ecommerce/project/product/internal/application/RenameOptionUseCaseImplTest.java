package com.ecommerce.project.product.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.RenameOptionCommand;
import com.ecommerce.project.product.internal.domain.Option;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import com.ecommerce.project.product.internal.persist.ProductRepository;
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
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class RenameOptionUseCaseImplTest {

    @Mock private ProductRepository productRepository;
    @Mock private AuthorizeSellerApi authorizeSellerApi;
    @InjectMocks private RenameOptionUseCaseImpl useCase;

    @Test
    @DisplayName("소유 판매자가 옵션 이름을 변경하면 저장된 이름을 반환한다")
    void renames_owned_option() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option option = product.addOption("색상", "실버");
        ReflectionTestUtils.setField(option, "id", 20L);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L)))
                .thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));
        when(productRepository.saveAndFlush(product)).thenReturn(product);

        // when
        var result = useCase.execute(new RenameOptionCommand(1L, 10L, 20L, "Color"));

        // then
        assertEquals(20L, result.optionId());
        assertEquals("Color", result.name());
        assertEquals("Color", option.getName());
        verify(productRepository).saveAndFlush(product);
    }

    @Test
    @DisplayName("상품에 속하지 않은 옵션 ID는 변경하거나 저장하지 않는다")
    void rejects_option_outside_product() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option option = product.addOption("색상", "실버");
        ReflectionTestUtils.setField(option, "id", 20L);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L)))
                .thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new RenameOptionCommand(1L, 10L, 99L, "Color")));
        assertEquals(ProductErrorCode.OPTION_NOT_FOUND, error.getErrorCode());
        assertEquals("색상", option.getName());
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("대소문자만 다른 중복 이름은 거부하고 저장하지 않는다")
    void rejects_duplicate_option_name() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option color = product.addOption("Color", "Silver");
        ReflectionTestUtils.setField(color, "id", 20L);
        product.addOption("Size", "Medium");
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L)))
                .thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new RenameOptionCommand(1L, 10L, 20L, "size")));
        assertEquals(ProductErrorCode.OPTION_NAME_DUPLICATED, error.getErrorCode());
        assertEquals("Color", color.getName());
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("권한이 없는 판매자는 상품을 조회하거나 변경하지 않는다")
    void rejects_unauthorized_seller() {
        // given
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L)))
                .thenReturn(new AuthorizeSellerRes(false));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new RenameOptionCommand(1L, 10L, 20L, "Color")));
        assertEquals(ProductErrorCode.SELLER_NOT_AUTHORIZED, error.getErrorCode());
        verify(productRepository, never()).findForChange(any());
        verify(productRepository, never()).saveAndFlush(any());
    }
}
