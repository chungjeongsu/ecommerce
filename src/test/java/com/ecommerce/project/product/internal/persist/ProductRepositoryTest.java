package com.ecommerce.project.product.internal.persist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.domain.OptionValue;
import jakarta.persistence.EntityManager;
import com.ecommerce.project.support.MySqlDataJpaTest;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@MySqlDataJpaTest
class ProductRepositoryTest {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("Variant ID로 소유 상품을 조회하고 없는 Variant는 빈 결과를 반환한다")
    void finds_owner_by_variant_id() {
        // given
        Product product = Product.of(7L, "재고상품", null);
        var variant = product.addVariant(1000, List.of());
        productRepository.saveAndFlush(product);
        Long variantId = variant.getId();
        entityManager.clear();
        // when
        Product found = productRepository.findByVariantId(variantId).orElseThrow();
        // then
        assertEquals(7L, found.getSellerId());
        assertEquals(variantId, found.getVariants().getFirst().getId());
        assertTrue(productRepository.findByVariantId(Long.MAX_VALUE).isEmpty());
    }

    @Test
    @DisplayName("삭제한 미사용 옵션값은 다시 조회해도 나타나지 않는다")
    void removed_option_value_disappears_after_reload() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        product.addOption("Color", "Silver", "Black");
        Product saved = productRepository.saveAndFlush(product);
        Long productId = saved.getId();
        Long blackId = saved.getOptions().get(0).getOptionValues().get(1).getId();
        entityManager.clear();

        // when
        Product loaded = productRepository.findForChange(productId).orElseThrow();
        OptionValue black = loaded.getOptions().get(0).getOptionValues().stream()
                .filter(value -> blackId.equals(value.getId())).findFirst().orElseThrow();
        loaded.removeOptionValue(black);
        productRepository.saveAndFlush(loaded);
        entityManager.clear();

        // then
        Product reloaded = productRepository.findForChange(productId).orElseThrow();
        assertEquals(1, reloaded.getOptions().get(0).getOptionValues().size());
        assertFalse(reloaded.getOptions().get(0).getOptionValues().stream()
                .anyMatch(value -> blackId.equals(value.getId())));
    }

    @Test
    @DisplayName("상품을 저장하고 판매자와 상품명으로 조회할 수 있다")
    void product_can_be_saved_and_found_by_seller_and_name() {
        // given
        Product product = Product.of(1L, "노트북 거치대", "알루미늄 거치대");

        // when
        Product savedProduct = productRepository.save(product);
        Product foundProduct = productRepository.findBySellerIdAndName(1L, "노트북 거치대").orElseThrow();

        // then
        assertNotNull(savedProduct.getId());
        assertEquals(savedProduct.getId(), foundProduct.getId());
        assertEquals(1L, foundProduct.getSellerId());
        assertEquals(ProductStatus.ACTIVE, foundProduct.getStatus());
    }

    @Test
    @DisplayName("Variant 변경용 Product 조회 시 Option을 함께 조회할 수 있다")
    void product_can_be_found_for_change_with_options() {
        Product product = Product.of(1L, "변경상품", null);
        product.addOption("색상", "검정");
        Product savedProduct = productRepository.saveAndFlush(product);

        Product foundProduct = productRepository.findForChange(savedProduct.getId()).orElseThrow();

        assertEquals(savedProduct.getId(), foundProduct.getId());
        assertEquals(1, foundProduct.getOptions().size());
        assertEquals(1, foundProduct.getOptions().getFirst().getOptionValues().size());
    }

    @Test
    @DisplayName("Option이 없는 Product도 Variant 변경용으로 조회할 수 있다")
    void product_without_options_can_be_found_for_change() {
        // given
        Product product = Product.of(1L, "옵션없는상품", null);
        Product savedProduct = productRepository.saveAndFlush(product);

        // when
        Product foundProduct = productRepository.findForChange(savedProduct.getId()).orElseThrow();

        // then
        assertEquals(savedProduct.getId(), foundProduct.getId());
        assertEquals(0, foundProduct.getOptions().size());
    }

    @Test
    @DisplayName("조회된 Product에서 저장된 OptionValue ID를 찾을 수 있다")
    void found_product_can_find_saved_option_value() {
        // given
        Product product = Product.of(1L, "옵션상품", null);
        OptionValue optionValue = product.addOption("색상", "검정").getOptionValues().getFirst();
        Product savedProduct = productRepository.saveAndFlush(product);

        // when
        Product foundProduct = productRepository.findForChange(savedProduct.getId()).orElseThrow();
        List<OptionValue> foundOptionValues = foundProduct.findOptionValues(List.of(optionValue.getId()));

        // then
        assertEquals(1, foundOptionValues.size());
        assertEquals(optionValue.getId(), foundOptionValues.getFirst().getId());
    }

    @Test
    @DisplayName("Variant ID로 가격 변경용 Product를 조회할 수 있다")
    void product_can_be_found_for_variant_price_change() {
        // given
        Product product = Product.of(1L, "가격변경상품", null);
        var variant = product.addVariant(10000, List.of());
        Product savedProduct = productRepository.saveAndFlush(product);

        // when
        Product foundProduct = productRepository.findByVariantIdForChange(variant.getId()).orElseThrow();

        // then
        assertEquals(savedProduct.getId(), foundProduct.getId());
        assertEquals(variant.getId(), foundProduct.getVariants().getFirst().getId());
    }

    @Test
    @DisplayName("같은 판매자의 다른 상품명은 중복으로 조회된다")
    void duplicate_name_is_found_for_another_product_of_same_seller() {
        // given
        Product firstProduct = productRepository.saveAndFlush(Product.of(1L, "첫 번째 상품", null));
        Product secondProduct = productRepository.saveAndFlush(Product.of(1L, "두 번째 상품", null));

        // when
        boolean duplicated = productRepository.existsBySellerIdAndNameAndIdNot(
                firstProduct.getSellerId(),
                secondProduct.getName(),
                firstProduct.getId()
        );

        // then
        assertTrue(duplicated);
    }

    @Test
    @DisplayName("현재 상품 자신과 같은 상품명은 중복으로 조회되지 않는다")
    void same_product_is_excluded_from_duplicate_check() {
        // given
        Product product = productRepository.saveAndFlush(Product.of(1L, "상품명", null));

        // when
        boolean duplicated = productRepository.existsBySellerIdAndNameAndIdNot(
                product.getSellerId(), product.getName(), product.getId());

        // then
        assertFalse(duplicated);
    }

    @Test
    @DisplayName("다른 판매자의 같은 상품명은 중복으로 조회되지 않는다")
    void same_name_for_another_seller_is_not_duplicated() {
        // given
        Product product = productRepository.saveAndFlush(Product.of(1L, "상품명", null));

        // when
        boolean duplicated = productRepository.existsBySellerIdAndNameAndIdNot(
                2L, product.getName(), product.getId());

        // then
        assertFalse(duplicated);
    }
    @Test
    @DisplayName("삭제 상품과 Variant도 조회와 잠금 및 복구를 위해 저장소에서 숨기지 않는다")
    void includesDeletedRows() {
        // given
        Product product = Product.of(7L, "삭제조회상품", null);
        var variant = product.addVariant(100, List.of());
        product.deleteVariant(variant);
        product.delete();
        productRepository.saveAndFlush(product);
        Long productId = product.getId();
        Long variantId = variant.getId();
        entityManager.clear();
        // when
        var loaded = productRepository.findByVariantIdForChange(variantId).orElseThrow();
        // then
        assertEquals(productId, loaded.getId());
        assertEquals(ProductStatus.DELETED, loaded.getStatus());
        assertEquals(com.ecommerce.project.product.internal.domain.VariantStatus.DELETED,
                loaded.getVariants().getFirst().getStatus());
        assertTrue(productRepository.findBySellerIdAndName(7L, "삭제조회상품").isPresent());
        loaded.restore();
        loaded.restoreVariant(loaded.getVariants().getFirst());
        productRepository.flush();
        entityManager.clear();
        assertEquals(ProductStatus.ACTIVE, productRepository.findById(productId).orElseThrow().getStatus());
    }
}
