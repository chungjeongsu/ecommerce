package com.ecommerce.project.product.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.AddOptionValueCommand;
import com.ecommerce.project.product.internal.domain.Option;
import com.ecommerce.project.product.internal.domain.OptionValue;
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
class AddOptionValueUseCaseImplTest {

    @Mock private ProductRepository productRepository;
    @Mock private AuthorizeSellerApi authorizeSellerApi;
    @InjectMocks private AddOptionValueUseCaseImpl useCase;

    @Test
    @DisplayName("소유 판매자가 옵션값을 추가하면 저장된 ID와 이름을 반환한다")
    void adds_value() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option option = product.addOption("색상", "실버");
        ReflectionTestUtils.setField(option, "id", 20L);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));
        when(productRepository.saveAndFlush(product)).thenAnswer(invocation -> {
            OptionValue added = option.getOptionValues().get(1);
            ReflectionTestUtils.setField(added, "id", 30L);
            return product;
        });

        // when
        var result = useCase.execute(new AddOptionValueCommand(1L, 10L, 20L, "검정"));

        // then
        assertEquals(30L, result.optionValueId());
        assertEquals("검정", result.name());
        verify(productRepository).saveAndFlush(product);
    }

    @Test
    @DisplayName("다른 상품의 옵션은 변경하지 않는다")
    void rejects_foreign_option() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option option = product.addOption("색상", "실버");
        ReflectionTestUtils.setField(option, "id", 20L);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new AddOptionValueCommand(1L, 10L, 99L, "검정")));
        assertEquals(ProductErrorCode.OPTION_NOT_FOUND, error.getErrorCode());
        assertEquals(1, option.getOptionValues().size());
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("대소문자만 다른 옵션값은 중복 등록할 수 없다")
    void rejects_duplicate_value() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option option = product.addOption("Color", "Silver");
        ReflectionTestUtils.setField(option, "id", 20L);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new AddOptionValueCommand(1L, 10L, 20L, "silver")));
        assertEquals(ProductErrorCode.OPTION_VALUE_NAME_DUPLICATED, error.getErrorCode());
        assertEquals(1, option.getOptionValues().size());
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("권한 없는 판매자는 옵션값을 추가할 수 없다")
    void rejects_unauthorized_seller() {
        // given
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(false));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new AddOptionValueCommand(1L, 10L, 20L, "검정")));
        assertEquals(ProductErrorCode.SELLER_NOT_AUTHORIZED, error.getErrorCode());
        verify(productRepository, never()).findForChange(any());
    }
}
