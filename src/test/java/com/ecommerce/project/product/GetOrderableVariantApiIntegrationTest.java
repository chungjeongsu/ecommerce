package com.ecommerce.project.product;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.ecommerce.project.product.api.GetOrderableVariantApi;
import com.ecommerce.project.product.api.request.GetOrderableVariantReq;
import com.ecommerce.project.product.internal.domain.Option;
import com.ecommerce.project.product.internal.domain.Product;
import com.ecommerce.project.product.internal.domain.ProductStatus;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.support.MySqlSpringBootTest;
import jakarta.transaction.Transactional;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@MySqlSpringBootTest
@Transactional
class GetOrderableVariantApiIntegrationTest {
    @Autowired private GetOrderableVariantApi api;
    @Autowired private ProductRepository productRepository;

    @Test
    @DisplayName("공개 API가 저장된 Variant의 현재 가격과 옵션 표시 정보를 반환한다")
    void returns_saved_orderable_variant() {
        // given
        Product product = Product.of(1L, "노트북 거치대", null);
        Option color = product.addOption("Color", "Silver");
        var variant = product.addVariant(10000, List.of(color.getOptionValues().get(0)));
        product.activateVariant(variant);
        product.changeStatus(ProductStatus.ON_SALE);
        productRepository.saveAndFlush(product);

        // when
        var response = api.execute(new GetOrderableVariantReq(variant.getId()));

        // then
        assertEquals(product.getId(), response.productId());
        assertEquals(variant.getId(), response.variantId());
        assertEquals("노트북 거치대", response.productName());
        assertEquals(10000, response.unitPrice());
        assertEquals("Color", response.options().get(0).optionName());
        assertEquals("Silver", response.options().get(0).valueName());
    }
}
