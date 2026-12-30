package com.ecommerce.project.product.internal.application;

import com.ecommerce.project.product.api.request.LockProductVariantsReq;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class LockProductVariantsApiImplTest {
    @Test
    @DisplayName("중복 Variant를 제거하고 서로 다른 상품 루트를 ID 오름차순으로 잠근다")
    void locksSortedUniqueRoots() {
        // given
        ProductRepository repository = mock(ProductRepository.class);
        Product first = Product.of(1L, "첫번째상품", null);
        Product second = Product.of(1L, "두번째상품", null);
        var option = first.addOption("색상", "빨강", "파랑");
        var a = first.addVariant(100, List.of(option.getOptionValues().getFirst()));
        var c = first.addVariant(300, List.of(option.getOptionValues().getLast()));
        var b = second.addVariant(200, List.of());
        ReflectionTestUtils.setField(first, "id", 10L);
        ReflectionTestUtils.setField(second, "id", 20L);
        ReflectionTestUtils.setField(a, "id", 1L);
        ReflectionTestUtils.setField(b, "id", 2L);
        ReflectionTestUtils.setField(c, "id", 3L);
        second.deleteVariant(b);
        when(repository.findProductIdByVariantId(1L)).thenReturn(Optional.of(10L));
        when(repository.findProductIdByVariantId(3L)).thenReturn(Optional.of(10L));
        when(repository.findProductIdByVariantId(2L)).thenReturn(Optional.of(20L));
        when(repository.lockRootId(10L)).thenReturn(Optional.of(10L));
        when(repository.lockRootId(20L)).thenReturn(Optional.of(20L));
        when(repository.findForChange(10L)).thenReturn(Optional.of(first));
        when(repository.findForChange(20L)).thenReturn(Optional.of(second));
        // when
        var result = new LockProductVariantsApiImpl(repository).execute(new LockProductVariantsReq(List.of(2L, 1L, 3L, 2L)));
        // then
        var order = inOrder(repository);
        order.verify(repository).findProductIdByVariantId(2L);
        order.verify(repository).findProductIdByVariantId(1L);
        order.verify(repository).findProductIdByVariantId(3L);
        order.verify(repository).lockRootId(10L);
        order.verify(repository).lockRootId(20L);
        order.verify(repository).findForChange(10L);
        order.verify(repository).findForChange(20L);
        assertThat(result.variants()).hasSize(3);
        assertThat(result.variants().getFirst().variantDeleted()).isTrue();
        assertThat(result.variants().getFirst().unitPrice()).isEqualTo(200);
    }

    @Test
    @DisplayName("존재하지 않는 Variant는 루트를 잠그기 전에 거절한다")
    void missingVariant() {
        // given
        ProductRepository repository = mock(ProductRepository.class);
        // when & then
        assertThatThrownBy(() -> new LockProductVariantsApiImpl(repository)
                .execute(new LockProductVariantsReq(List.of(1L)))).isInstanceOf(RuntimeException.class);
        verify(repository, never()).findForChange(any());
    }
}
