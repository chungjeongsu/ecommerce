package com.ecommerce.project.product.internal.domain;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class ProductDeletionTest {
    @Test
    @DisplayName("상품 삭제와 복구는 Variant의 개별 삭제 상태와 참조를 보존한다")
    void preservesChildren() {
        // given
        Product product = Product.of(1L, "테스트상품", null);
        Variant variant = product.addVariant(100, List.of());
        // when
        product.deleteVariant(variant);
        product.delete();
        product.restore();
        // then
        assertThat(product.getStatus()).isEqualTo(ProductStatus.ACTIVE);
        assertThat(variant.getStatus()).isEqualTo(VariantStatus.DELETED);
        assertThat(variant.getProduct()).isSameAs(product);
    }

    @Test
    @DisplayName("삭제 상품의 변경과 하위 Variant 복구는 상태를 보존하며 거부한다")
    void blocksChanges() {
        // given
        Product product = Product.of(1L, "테스트상품", null);
        Variant variant = product.addVariant(100, List.of());
        product.deleteVariant(variant);
        product.delete();
        // when & then
        assertThatThrownBy(() -> product.changeName("새상품명")).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> product.restoreVariant(variant)).isInstanceOf(RuntimeException.class);
        assertThat(product.getName()).isEqualTo("테스트상품");
        assertThat(variant.getStatus()).isEqualTo(VariantStatus.DELETED);
    }
    @Test
    @DisplayName("삭제 Variant의 조합과 옵션값은 계속 사용 중이며 가격 변경은 거부한다")
    void preservesDeletedVariantRules() {
        // given
        Product product = Product.of(1L, "테스트상품", null);
        var option = product.addOption("색상", "빨강", "파랑");
        var value = option.getOptionValues().getFirst();
        var variant = product.addVariant(100, List.of(value));
        product.deleteVariant(variant);
        // when & then
        assertThatThrownBy(() -> product.addVariant(200, List.of(value))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> product.removeOptionValue(value)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> product.changeOptionValueName(value, "초록")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> product.changeVariantPrice(variant, 200)).isInstanceOf(RuntimeException.class);
        assertThat(variant.getPrice()).isEqualTo(100);
        assertThat(variant.getOptionValues()).containsExactly(value);
    }

    @Test
    @DisplayName("Variant가 없어도 삭제 상품을 복구할 수 있다")
    void restoresWithoutVariant() {
        // given
        Product product = Product.of(1L, "테스트상품", null);
        product.delete();
        // when
        product.restore();
        // then
        assertThat(product.getStatus()).isEqualTo(ProductStatus.ACTIVE);
        assertThat(product.getVariants()).isEmpty();
    }

    @Test
    @DisplayName("Variant 복구는 삭제 상태만 바꾸고 조합과 가격을 보존한다")
    void restoresVariant() {
        // given
        Product product = Product.of(1L, "테스트상품", null);
        var variant = product.addVariant(100, List.of());
        product.deleteVariant(variant);
        // when
        product.restoreVariant(variant);
        // then
        assertThat(variant.getStatus()).isEqualTo(VariantStatus.ACTIVE);
        assertThat(variant.getPrice()).isEqualTo(100);
    }
}
