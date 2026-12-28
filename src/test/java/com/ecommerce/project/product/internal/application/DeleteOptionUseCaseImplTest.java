package com.ecommerce.project.product.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.DeleteOptionCommand;
import com.ecommerce.project.product.internal.domain.Option;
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
class DeleteOptionUseCaseImplTest {
    @Mock private ProductRepository productRepository;
    @Mock private AuthorizeSellerApi authorizeSellerApi;
    @InjectMocks private DeleteOptionUseCaseImpl useCase;

    @Test
    @DisplayName("Variant가 없으면 옵션을 삭제하고 ID를 반환한다")
    void deletes_option_without_variant() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option option = product.addOption("Color", "Silver");
        ReflectionTestUtils.setField(option, "id", 20L);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));
        when(productRepository.saveAndFlush(product)).thenReturn(product);

        // when
        var result = useCase.execute(new DeleteOptionCommand(1L, 10L, 20L));

        // then
        assertEquals(20L, result.optionId());
        assertEquals(0, product.getOptions().size());
        verify(productRepository).saveAndFlush(product);
    }

    @Test
    @DisplayName("Variant가 있으면 옵션을 삭제하지 않는다")
    void rejects_option_with_variant() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option option = product.addOption("Color", "Silver");
        ReflectionTestUtils.setField(option, "id", 20L);
        product.addVariant(10000, List.of(option.getOptionValues().get(0)));
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L))).thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new DeleteOptionCommand(1L, 10L, 20L)));
        assertEquals(ProductErrorCode.OPTION_IN_USE, error.getErrorCode());
        assertEquals(1, product.getOptions().size());
        verify(productRepository, never()).saveAndFlush(any());
    }
}
