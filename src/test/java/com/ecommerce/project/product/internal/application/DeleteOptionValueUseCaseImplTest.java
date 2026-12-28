package com.ecommerce.project.product.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.DeleteOptionValueCommand;
import com.ecommerce.project.product.internal.domain.Option;
import com.ecommerce.project.product.internal.domain.OptionValue;
import com.ecommerce.project.product.internal.domain.Product;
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
class DeleteOptionValueUseCaseImplTest {
    @Mock private ProductRepository productRepository;
    @Mock private AuthorizeSellerApi authorizeSellerApi;
    @InjectMocks private DeleteOptionValueUseCaseImpl useCase;

    @Test
    @DisplayName("사용하지 않는 옵션값을 삭제하고 ID를 반환한다")
    void deletes_unused_value() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option option = product.addOption("Color", "Silver", "Black");
        OptionValue black = option.getOptionValues().get(1);
        ReflectionTestUtils.setField(option, "id", 20L);
        ReflectionTestUtils.setField(black, "id", 30L);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));
        when(productRepository.saveAndFlush(product)).thenReturn(product);

        // when
        var result = useCase.execute(new DeleteOptionValueCommand(1L, 10L, 20L, 30L));

        // then
        assertEquals(30L, result.optionValueId());
        assertEquals(1, option.getOptionValues().size());
        verify(productRepository).saveAndFlush(product);
    }

    @Test
    @DisplayName("사용 중인 옵션값은 삭제하거나 저장하지 않는다")
    void rejects_used_value() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option option = product.addOption("Color", "Silver", "Black");
        OptionValue silver = option.getOptionValues().get(0);
        ReflectionTestUtils.setField(option, "id", 20L);
        ReflectionTestUtils.setField(silver, "id", 30L);
        product.addVariant(10000, List.of(silver));
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new DeleteOptionValueCommand(1L, 10L, 20L, 30L)));
        assertEquals(ProductErrorCode.OPTION_VALUE_IN_USE, error.getErrorCode());
        assertEquals(2, option.getOptionValues().size());
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("마지막 옵션값은 삭제할 수 없다")
    void rejects_last_value() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option option = product.addOption("Color", "Silver");
        OptionValue silver = option.getOptionValues().get(0);
        ReflectionTestUtils.setField(option, "id", 20L);
        ReflectionTestUtils.setField(silver, "id", 30L);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new DeleteOptionValueCommand(1L, 10L, 20L, 30L)));
        assertEquals(ProductErrorCode.LAST_OPTION_VALUE, error.getErrorCode());
        verify(productRepository, never()).saveAndFlush(any());
    }
}
