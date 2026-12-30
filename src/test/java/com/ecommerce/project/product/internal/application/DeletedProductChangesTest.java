package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.product.internal.application.command.*;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.exception.ProductErrorCode;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import com.ecommerce.project.user.api.response.AuthorizeSellerRes;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class DeletedProductChangesTest {
    @ParameterizedTest
    @ValueSource(strings = {"option", "value", "renameOption", "renameValue", "deleteOption", "deleteValue", "variant"})
    @DisplayName("옵션과 Variant의 일반 변경은 상품 루트를 잠근 후 삭제 상품을 거절한다")
    void rejectsDeletedProduct(String operation) {
        // given
        var repository = mock(ProductRepository.class);
        var seller = mock(AuthorizeSellerApi.class);
        var product = Product.of(1L, "삭제상품", null);
        var option = product.addOption("색상", "빨강", "파랑");
        ReflectionTestUtils.setField(option, "id", 2L);
        ReflectionTestUtils.setField(option.getOptionValues().getFirst(), "id", 3L);
        product.delete();
        when(repository.findForChange(10L)).thenReturn(Optional.of(product));
        when(seller.execute(any())).thenReturn(new AuthorizeSellerRes(true));
        Runnable change = switch (operation) {
            case "option" -> () -> new AddOptionUseCaseImpl(repository, seller).execute(new AddOptionCommand(1L,10L,"크기",List.of("소")));
            case "value" -> () -> new AddOptionValueUseCaseImpl(repository,seller).execute(new AddOptionValueCommand(1L,10L,2L,"초록"));
            case "renameOption" -> () -> new RenameOptionUseCaseImpl(repository,seller).execute(new RenameOptionCommand(1L,10L,2L,"컬러"));
            case "renameValue" -> () -> new RenameOptionValueUseCaseImpl(repository,seller).execute(new RenameOptionValueCommand(1L,10L,2L,3L,"초록"));
            case "deleteOption" -> () -> new DeleteOptionUseCaseImpl(repository,seller).execute(new DeleteOptionCommand(1L,10L,2L));
            case "deleteValue" -> () -> new DeleteOptionValueUseCaseImpl(repository,seller).execute(new DeleteOptionValueCommand(1L,10L,2L,3L));
            default -> () -> new AddVariantUseCaseImpl(repository,seller).execute(new AddVariantCommand(1L,10L,100,List.of(3L)));
        };
        // when & then
        assertThatThrownBy(change::run).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getErrorCode()).isEqualTo(ProductErrorCode.PRODUCT_DELETED));
        verify(repository).findForChange(10L);
        verify(repository, never()).saveAndFlush(any());
        assertThat(option.getName()).isEqualTo("색상");
        assertThat(option.getOptionValues()).hasSize(2);
    }
}
