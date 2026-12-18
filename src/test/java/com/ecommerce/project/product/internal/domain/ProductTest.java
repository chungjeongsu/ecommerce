package com.ecommerce.project.product.internal.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ProductTest {

    @Test
    @DisplayName("상품은 생성 시 판매 중지 상태로 시작한다")
    void product_starts_stopped() {
        // given & when
        Product product = Product.of(1L, "노트북 거치대", "알루미늄 거치대");

        // then
        assertEquals(ProductStatus.STOPPED, product.getStatus());
    }

    @Test
    @DisplayName("상품명은 3자 이상 12자 이하이어야 한다")
    void product_name_must_have_valid_length() {
        // when & then
        assertThrows(IllegalArgumentException.class, () -> Product.of(1L, "ab", null));
        assertThrows(IllegalArgumentException.class, () -> Product.of(1L, "1234567890123", null));
        assertThrows(IllegalArgumentException.class, () -> Product.of(1L, "   ", null));

        Product product = Product.of(1L, " 노트북 거치대 ", " 알루미늄 거치대 ");
        assertEquals("노트북 거치대", product.getName());
        assertEquals("알루미늄 거치대", product.getDescription());
    }

    @Test
    @DisplayName("판매자 ID는 필수이다")
    void seller_id_is_required() {
        // when & then
        assertThrows(IllegalArgumentException.class, () -> Product.of(null, "노트북 거치대", null));
    }

    @Test
    @DisplayName("상품 설명은 100자 이하이어야 한다")
    void product_description_must_not_exceed_100_characters() {
        // when & then
        assertThrows(IllegalArgumentException.class, () -> Product.of(1L, "노트북 거치대", "a".repeat(101)));
        assertDoesNotThrow(() -> Product.of(1L, "노트북 거치대", "a".repeat(100)));
        assertThrows(IllegalArgumentException.class, () -> Product.of(1L, "노트북 거치대", "   "));
    }

    @Test
    @DisplayName("상품은 동일한 옵션명을 중복 등록할 수 없다")
    void product_cannot_have_duplicate_option_names() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        product.addOption("Color", "Red");

        // when & then
        assertThrows(IllegalStateException.class, () -> product.addOption("color", "Blue"));
    }

    @Test
    @DisplayName("상품 옵션은 동일한 옵션값을 중복 등록할 수 없다")
    void option_cannot_have_duplicate_values() {
        // given
        Option option = Product.of(1L, "노트북 거치대", null).addOption("색상", "Silver");

        // when & then
        assertThrows(IllegalStateException.class, () -> option.addValue("silver"));
    }

    @Test
    @DisplayName("Variant 가격은 음수일 수 없다")
    void variant_price_cannot_be_negative() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        OptionValue optionValue = product.addOption("색상", "실버").getOptionValues().get(0);

        // when & then
        assertThrows(IllegalArgumentException.class, () -> product.addVariant(-1, List.of(optionValue)));
    }

    @Test
    @DisplayName("OptionValue ID가 중복되면 조회할 수 없다")
    void option_value_ids_cannot_be_duplicated() {
        // given
        Product product = Product.of(1L, "테스트상품", null);

        // when & then
        assertThrows(IllegalArgumentException.class, () -> product.findOptionValues(List.of(1L, 1L)));
    }

    @Test
    @DisplayName("상품에 속하지 않은 OptionValue ID는 조회할 수 없다")
    void option_value_ids_must_belong_to_product() {
        // given
        Product product = Product.of(1L, "테스트상품", null);
        product.addOption("색상", "검정");

        // when & then
        assertThrows(IllegalArgumentException.class, () -> product.findOptionValues(List.of(999L)));
    }

    @Test
    @DisplayName("빈 OptionValue ID 목록은 빈 목록으로 조회된다")
    void empty_option_value_ids_returns_empty_list() {
        // given
        Product product = Product.of(1L, "테스트상품", null);

        // when
        List<OptionValue> optionValues = product.findOptionValues(List.of());

        // then
        assertEquals(List.of(), optionValues);
    }

    @Test
    @DisplayName("Variant는 다른 상품의 옵션값을 사용할 수 없다")
    void variant_cannot_use_value_from_another_product() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Product anotherProduct = Product.of(2L, "무선 마우스", null);
        OptionValue foreignValue = anotherProduct.addOption("색상", "검정").getOptionValues().get(0);
        product.addOption("색상", "실버");

        // when & then
        assertThrows(IllegalArgumentException.class, () -> product.addVariant(10000, List.of(foreignValue)));
    }

    @Test
    @DisplayName("Variant는 하나의 옵션에서 여러 옵션값을 선택할 수 없다")
    void variant_cannot_use_multiple_values_from_same_option() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option option = product.addOption("색상", "실버");
        OptionValue silver = option.getOptionValues().get(0);
        OptionValue black = option.addValue("검정");

        // when & then
        assertThrows(IllegalArgumentException.class, () -> product.addVariant(10000, List.of(silver, black)));
    }

    @Test
    @DisplayName("동일한 옵션 조합의 Variant는 중복 등록할 수 없다")
    void variant_option_combination_cannot_be_duplicated() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        OptionValue optionValue = product.addOption("색상", "실버").getOptionValues().get(0);
        product.addVariant(10000, List.of(optionValue));

        // when & then
        assertThrows(IllegalStateException.class, () -> product.addVariant(12000, List.of(optionValue)));
    }

    @Test
    @DisplayName("판매 가능한 Variant가 있어야 상품을 판매 상태로 변경할 수 있다")
    void product_can_be_on_sale_only_with_active_variant() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option option = product.addOption("색상", "실버");
        OptionValue optionValue = option.getOptionValues().get(0);

        // when & then
        assertThrows(IllegalStateException.class, () -> product.changeStatus(ProductStatus.ON_SALE));

        Variant variant = product.addVariant(10000, List.of(optionValue));
        product.activateVariant(variant);
        product.changeStatus(ProductStatus.ON_SALE);

        assertEquals(ProductStatus.ON_SALE, product.getStatus());
    }

    @Test
    @DisplayName("상품 판매를 중지해도 Variant 조합과 가격은 유지된다")
    void stopping_product_preserves_variant() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option color = product.addOption("Color", "Silver");
        OptionValue silver = color.getOptionValues().get(0);
        Variant variant = product.addVariant(10000, List.of(silver));
        product.activateVariant(variant);
        product.changeStatus(ProductStatus.ON_SALE);

        // when
        product.changeStatus(ProductStatus.STOPPED);

        // then
        assertEquals(ProductStatus.STOPPED, product.getStatus());
        assertEquals(VariantStatus.ACTIVE, variant.getStatus());
        assertEquals(10000, variant.getPrice());
        assertEquals(List.of(silver), variant.getOptionValues());
    }

    @Test
    @DisplayName("같은 상품 상태로 다시 전환할 수 없다")
    void rejects_same_product_status() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);

        // when & then
        assertThrows(IllegalStateException.class, () -> product.changeStatus(ProductStatus.STOPPED));
        assertEquals(ProductStatus.STOPPED, product.getStatus());
    }

    @Test
    @DisplayName("ON_SALE 상품의 ACTIVE Variant만 주문 가능하다")
    void only_active_variant_of_on_sale_product_is_orderable() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option color = product.addOption("Color", "Silver", "Black");
        Variant active = product.addVariant(10000, List.of(color.getOptionValues().get(0)));
        Variant stopped = product.addVariant(12000, List.of(color.getOptionValues().get(1)));
        product.activateVariant(active);

        // when & then
        assertFalse(product.isOrderableVariant(active));
        product.changeStatus(ProductStatus.ON_SALE);
        assertTrue(product.isOrderableVariant(active));
        assertFalse(product.isOrderableVariant(stopped));
        product.changeStatus(ProductStatus.STOPPED);
        assertFalse(product.isOrderableVariant(active));
    }

    @Test
    @DisplayName("상품은 빈 Option을 생성할 수 없다")
    void product_cannot_create_empty_option() {
        Product product = Product.of(1L, "노트북 거치대", null);

        assertThrows(IllegalArgumentException.class, () -> product.addOption("색상"));
    }

    @Test
    @DisplayName("옵션값 생성에 실패하면 옵션을 상품에 남기지 않는다")
    void product_does_not_keep_partially_created_option() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);

        // when & then
        assertThrows(IllegalStateException.class, () -> product.addOption("색상", "Silver", "SILVER"));
        assertEquals(0, product.getOptions().size());

        assertThrows(IllegalArgumentException.class, () -> product.addOption("색상", "실버", ""));
        assertEquals(0, product.getOptions().size());
    }

    @Test
    @DisplayName("상품의 옵션 컬렉션은 외부에서 변경할 수 없다")
    void product_options_are_unmodifiable() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        product.addOption("색상", "실버");

        // when & then
        assertThrows(UnsupportedOperationException.class, () -> product.getOptions().clear());
    }

    @Test
    @DisplayName("상품의 Variant 컬렉션은 외부에서 변경할 수 없다")
    void product_variants_are_unmodifiable() {
        Product product = Product.of(1L, "노트북 거치대", null);
        OptionValue optionValue = product.addOption("색상", "실버").getOptionValues().get(0);
        product.addVariant(10000, List.of(optionValue));

        assertThrows(UnsupportedOperationException.class, () -> product.getVariants().clear());
    }

    @Test
    @DisplayName("Variant가 있으면 새로운 Option을 추가할 수 없다")
    void product_cannot_add_option_after_variant_exists() {
        Product product = Product.of(1L, "노트북 거치대", null);
        Option color = product.addOption("색상", "실버");
        Variant variant = product.addVariant(10000, List.of(color.getOptionValues().get(0)));

        assertThrows(IllegalStateException.class, () -> product.addOption("사이즈", "중간"));

        product.activateVariant(variant);
        assertThrows(IllegalStateException.class, () -> product.addOption("사이즈", "중간"));
    }

    @Test
    @DisplayName("Variant 조합은 OptionValue 입력 순서가 달라도 중복 등록할 수 없다")
    void variant_option_combination_is_order_independent() {
        Product product = Product.of(1L, "노트북 거치대", null);
        Option color = product.addOption("색상", "실버");
        Option size = product.addOption("사이즈", "중간");
        OptionValue silver = color.getOptionValues().get(0);
        OptionValue medium = size.getOptionValues().get(0);

        product.addVariant(10000, List.of(silver, medium));

        assertThrows(IllegalStateException.class, () -> product.addVariant(12000, List.of(medium, silver)));
    }

    @Test
    @DisplayName("Product Root는 Variant를 활성화하고 중지한다")
    void product_manages_variant_status() {
        Product product = Product.of(1L, "노트북 거치대", null);
        OptionValue optionValue = product.addOption("색상", "실버").getOptionValues().get(0);
        Variant variant = product.addVariant(10000, List.of(optionValue));

        product.activateVariant(variant);
        assertEquals(VariantStatus.ACTIVE, variant.getStatus());

        product.stopVariant(variant);
        assertEquals(VariantStatus.STOPPED, variant.getStatus());
    }

    @Test
    @DisplayName("Product Root는 Variant 가격을 변경한다")
    void product_changes_variant_price() {
        Product product = Product.of(1L, "노트북 거치대", null);
        OptionValue optionValue = product.addOption("색상", "실버").getOptionValues().get(0);
        Variant variant = product.addVariant(10000, List.of(optionValue));

        product.changeVariantPrice(variant, 12000);

        assertEquals(12000, variant.getPrice());
    }

    @Test
    @DisplayName("Product와 Option 계층의 이름 변경은 각 불변식을 지킨다")
    void product_changes_names_with_invariants() {
        Product product = Product.of(1L, "노트북 거치대", null);
        Option option = product.addOption("색상", "실버");
        OptionValue optionValue = option.getOptionValues().get(0);

        product.changeName(" 새 상품 ");
        product.changeDescription(" 새 설명 ");
        product.changeOptionName(option, "Color");
        product.changeOptionValueName(optionValue, "Silver");

        assertEquals("새 상품", product.getName());
        assertEquals("새 설명", product.getDescription());
        assertEquals("Color", option.getName());
        assertEquals("Silver", optionValue.getName());
    }

    @Test
    @DisplayName("다른 상품의 옵션 이름은 변경할 수 없다")
    void product_cannot_rename_foreign_option() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option foreign = Product.of(2L, "무선 마우스", null).addOption("색상", "검정");

        // when & then
        assertThrows(IllegalArgumentException.class, () -> product.changeOptionName(foreign, "Color"));
        assertEquals("색상", foreign.getName());
    }

    @Test
    @DisplayName("옵션 이름 변경은 길이와 중복 규칙을 지키며 실패 시 기존 이름을 유지한다")
    void product_rename_option_preserves_name_on_invalid_request() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option color = product.addOption("Color", "Silver");
        product.addOption("Size", "Medium");

        // when & then
        assertThrows(IllegalArgumentException.class, () -> product.changeOptionName(color, ""));
        assertThrows(IllegalArgumentException.class, () -> product.changeOptionName(color, "12345678901"));
        assertThrows(IllegalStateException.class, () -> product.changeOptionName(color, "size"));
        assertEquals("Color", color.getName());
    }

    @Test
    @DisplayName("Variant가 있어도 옵션 표시 이름은 변경할 수 있다")
    void product_can_rename_option_with_variant() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option color = product.addOption("색상", "실버");
        product.addVariant(10000, List.of(color.getOptionValues().get(0)));

        // when
        product.changeOptionName(color, "Color");

        // then
        assertEquals("Color", color.getName());
    }

    @Test
    @DisplayName("Variant가 있어도 옵션값을 추가하며 기존 Variant의 조합은 유지된다")
    void adds_option_value_without_changing_variant() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option color = product.addOption("색상", "실버");
        OptionValue silver = color.getOptionValues().get(0);
        Variant variant = product.addVariant(10000, List.of(silver));

        // when
        OptionValue black = product.addOptionValue(color, "검정");

        // then
        assertEquals(List.of(silver, black), color.getOptionValues());
        assertEquals(List.of(silver), variant.getOptionValues());
    }

    @Test
    @DisplayName("옵션값 추가 시 대소문자 무시 중복과 잘못된 이름을 거부한다")
    void rejects_invalid_option_value_without_changing_option() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option color = product.addOption("Color", "Silver");

        // when & then
        assertThrows(IllegalStateException.class, () -> product.addOptionValue(color, "silver"));
        assertThrows(IllegalArgumentException.class, () -> product.addOptionValue(color, ""));
        assertThrows(IllegalArgumentException.class, () -> product.addOptionValue(color, "12345678901"));
        assertEquals(1, color.getOptionValues().size());
    }

    @Test
    @DisplayName("다른 상품의 옵션에는 값을 추가할 수 없다")
    void rejects_foreign_option_value_addition() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option foreign = Product.of(2L, "무선 마우스", null).addOption("색상", "검정");

        // when & then
        assertThrows(IllegalArgumentException.class, () -> product.addOptionValue(foreign, "실버"));
        assertEquals(1, foreign.getOptionValues().size());
    }

    @Test
    @DisplayName("Variant가 사용하지 않는 옵션값의 이름은 변경할 수 있다")
    void renames_unused_option_value() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option color = product.addOption("Color", "Silver", "Black");
        OptionValue silver = color.getOptionValues().get(0);
        OptionValue black = color.getOptionValues().get(1);
        product.addVariant(10000, List.of(silver));

        // when
        product.changeOptionValueName(black, "Blue");

        // then
        assertEquals("Blue", black.getName());
        assertEquals("Silver", silver.getName());
    }

    @Test
    @DisplayName("활성 또는 중지된 Variant가 사용하는 옵션값은 이름을 변경할 수 없다")
    void rejects_used_option_value_rename() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option color = product.addOption("Color", "Silver", "Black");
        OptionValue silver = color.getOptionValues().get(0);
        OptionValue black = color.getOptionValues().get(1);
        Variant active = product.addVariant(10000, List.of(silver));
        Variant stopped = product.addVariant(12000, List.of(black));
        product.activateVariant(active);

        // when & then
        assertThrows(IllegalStateException.class, () -> product.changeOptionValueName(silver, "Gray"));
        assertThrows(IllegalStateException.class, () -> product.changeOptionValueName(black, "Blue"));
        assertEquals("Silver", silver.getName());
        assertEquals("Black", black.getName());
    }

    @Test
    @DisplayName("옵션값 이름 변경 시 대소문자 중복과 다른 상품의 값을 거부한다")
    void rejects_invalid_option_value_rename() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option color = product.addOption("Color", "Silver", "Black");
        OptionValue black = color.getOptionValues().get(1);
        OptionValue foreign = Product.of(2L, "무선 마우스", null)
                .addOption("Color", "Blue").getOptionValues().get(0);

        // when & then
        assertThrows(IllegalStateException.class, () -> product.changeOptionValueName(black, "silver"));
        assertThrows(IllegalArgumentException.class, () -> product.changeOptionValueName(black, ""));
        assertThrows(IllegalArgumentException.class, () -> product.changeOptionValueName(black, "12345678901"));
        assertThrows(IllegalArgumentException.class, () -> product.changeOptionValueName(foreign, "Green"));
        assertEquals("Black", black.getName());
        assertEquals("Blue", foreign.getName());
    }

    @Test
    @DisplayName("사용하지 않는 옵션값을 삭제하면 다른 값은 유지된다")
    void removes_unused_option_value() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option color = product.addOption("Color", "Silver", "Black");
        OptionValue silver = color.getOptionValues().get(0);
        OptionValue black = color.getOptionValues().get(1);

        // when
        product.removeOptionValue(black);

        // then
        assertEquals(List.of(silver), color.getOptionValues());
    }

    @Test
    @DisplayName("Variant가 사용하는 옵션값과 마지막 값은 삭제할 수 없다")
    void rejects_used_or_last_option_value_removal() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option color = product.addOption("Color", "Silver", "Black");
        OptionValue silver = color.getOptionValues().get(0);
        OptionValue black = color.getOptionValues().get(1);
        product.addVariant(10000, List.of(silver));

        // when & then
        assertThrows(IllegalStateException.class, () -> product.removeOptionValue(silver));
        assertEquals(List.of(silver, black), color.getOptionValues());
        product.removeOptionValue(black);
        assertThrows(IllegalStateException.class, () -> product.removeOptionValue(silver));
        assertEquals(List.of(silver), color.getOptionValues());
    }

    @Test
    @DisplayName("Variant가 없으면 옵션과 그 값을 함께 삭제한다")
    void removes_option_without_variant() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option color = product.addOption("Color", "Silver", "Black");
        Option size = product.addOption("Size", "Medium");

        // when
        product.removeOption(color);

        // then
        assertEquals(List.of(size), product.getOptions());
        assertEquals(2, color.getOptionValues().size());
    }

    @Test
    @DisplayName("Variant가 있으면 옵션을 삭제하지 않는다")
    void rejects_option_removal_with_variant() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option color = product.addOption("Color", "Silver");
        product.addVariant(10000, List.of(color.getOptionValues().get(0)));

        // when & then
        assertThrows(IllegalStateException.class, () -> product.removeOption(color));
        assertEquals(List.of(color), product.getOptions());
    }

    @Test
    @DisplayName("상품 기본 정보는 전달된 값만 변경하고 나머지 값은 유지한다")
    void product_changes_information_atomically() {
        // given
        Product product = Product.of(1L, "기존 상품", "기존 설명");

        // when
        product.changeInformation("새 상품", product.getDescription());

        // then
        assertEquals("새 상품", product.getName());
        assertEquals("기존 설명", product.getDescription());
    }

    @Test
    @DisplayName("상품 설명은 null로 변경할 수 있다")
    void product_can_clear_description() {
        // given
        Product product = Product.of(1L, "기존 상품", "기존 설명");

        // when
        product.changeInformation(product.getName(), null);

        // then
        assertEquals(null, product.getDescription());
    }

    @Test
    @DisplayName("상품 기본 정보 검증에 실패하면 기존 상태를 유지한다")
    void product_information_does_not_change_when_validation_fails() {
        // given
        Product product = Product.of(1L, "기존 상품", "기존 설명");

        // when & then
        assertThrows(IllegalArgumentException.class,
                () -> product.changeInformation("새 상품", "   "));
        assertEquals("기존 상품", product.getName());
        assertEquals("기존 설명", product.getDescription());
    }
}
