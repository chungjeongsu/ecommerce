package com.ecommerce.project.product.internal.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.product.internal.application.command.AddOptionCommand;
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
class AddOptionUseCaseImplTest {

    @Mock private ProductRepository productRepository;
    @Mock private AuthorizeSellerApi authorizeSellerApi;
    @InjectMocks private AddOptionUseCaseImpl useCase;

    @Test
    @DisplayName("소유 판매자가 옵션과 첫 옵션값을 함께 추가한다")
    void adds_option_and_values() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Product persisted = Product.of(1L, "노트북 거치대", null);
        Option persistedOption = persisted.addOption("색상", "실버", "검정");
        ReflectionTestUtils.setField(persistedOption, "id", 30L);
        ReflectionTestUtils.setField(persistedOption.getOptionValues().get(0), "id", 31L);
        ReflectionTestUtils.setField(persistedOption.getOptionValues().get(1), "id", 32L);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L)))
                .thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));
        when(productRepository.saveAndFlush(product)).thenReturn(persisted);

        // when
        var result = useCase.execute(new AddOptionCommand(1L, 10L, "색상", List.of("실버", "검정")));

        // then
        assertEquals("색상", result.name());
        assertEquals(30L, result.optionId());
        assertEquals(List.of("실버", "검정"), result.values().stream().map(v -> v.name()).toList());
        assertEquals(List.of(31L, 32L), result.values().stream().map(v -> v.optionValueId()).toList());
        assertEquals(1, product.getOptions().size());
        verify(productRepository).saveAndFlush(product);
    }

    @Test
    @DisplayName("소유자가 아니면 옵션을 추가하거나 저장하지 않는다")
    void rejects_non_owner() {
        // given
        Product product = Product.of(2L, "노트북 거치대", null);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L)))
                .thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new AddOptionCommand(1L, 10L, "색상", List.of("실버"))));
        assertEquals(ProductErrorCode.PRODUCT_OWNER_MISMATCH, error.getErrorCode());
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("판매자 권한이 없으면 상품을 조회하거나 옵션을 저장하지 않는다")
    void rejects_unauthorized_seller() {
        // given
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L)))
                .thenReturn(new AuthorizeSellerRes(false));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new AddOptionCommand(1L, 10L, "색상", List.of("실버"))));
        assertEquals(ProductErrorCode.SELLER_NOT_AUTHORIZED, error.getErrorCode());
        verify(productRepository, never()).findForChange(any());
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("옵션값 검증에 실패하면 옵션이 남지 않고 저장하지 않는다")
    void rejects_invalid_values_atomically() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L)))
                .thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new AddOptionCommand(1L, 10L, "색상", List.of("Silver", "SILVER"))));
        assertEquals(ProductErrorCode.OPTION_CONFLICT, error.getErrorCode());
        assertEquals(0, product.getOptions().size());
        verify(productRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("Variant가 있으면 새 옵션을 저장하지 않는다")
    void rejects_option_after_variant_exists() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        var color = product.addOption("색상", "실버");
        product.addVariant(10000, List.of(color.getOptionValues().get(0)));
        when(authorizeSellerApi.execute(new AuthorizeSellerReq(1L)))
                .thenReturn(new AuthorizeSellerRes(true));
        when(productRepository.findForChange(10L)).thenReturn(Optional.of(product));

        // when & then
        BusinessException error = assertThrows(BusinessException.class,
                () -> useCase.execute(new AddOptionCommand(1L, 10L, "사이즈", List.of("중간"))));
        assertEquals(ProductErrorCode.OPTION_CONFLICT, error.getErrorCode());
        assertEquals(1, product.getOptions().size());
        verify(productRepository, never()).saveAndFlush(any());
    }
}
