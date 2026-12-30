package com.ecommerce.project.product;

import com.ecommerce.project.product.internal.application.usecase.*;
import com.ecommerce.project.product.internal.application.command.*;
import com.ecommerce.project.product.internal.domain.*;
import com.ecommerce.project.product.internal.persist.ProductRepository;
import com.ecommerce.project.inventory.internal.domain.*;
import com.ecommerce.project.inventory.internal.persist.InventoryRepository;
import com.ecommerce.project.user.internal.domain.*;
import com.ecommerce.project.user.internal.persist.UserRepository;
import com.ecommerce.project.order.internal.domain.OrderItem;
import com.ecommerce.project.support.MySqlSpringBootTest;
import jakarta.persistence.EntityManager;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.*;

@MySqlSpringBootTest
class ProductDeletionHistoryIntegrationTest {
    @Autowired DeleteProductUseCase deletion;
    @Autowired CreateProductUseCase creation;
    @Autowired ProductRepository products;
    @Autowired InventoryRepository inventories;
    @Autowired UserRepository users;
    @Autowired PlatformTransactionManager manager;
    @Autowired EntityManager em;

    @Test
    @DisplayName("혼합 Variant 상품 삭제는 모든 재고를 마감하고 옵션·주문 스냅샷·상품명 중복을 보존한다")
    void preservesHistoryAndClosesAllVariants() {
        // given
        var tx = new TransactionTemplate(manager);
        long[] ids = tx.execute(s -> {
            var seller = users.saveAndFlush(User.of("seller", UUID.randomUUID()+"@example.com", "$2a$10$"+"a".repeat(53), UserRole.SELLER));
            var product = Product.of(seller.getId(), "상품이름", null);
            var option = product.addOption("색상", "빨강", "파랑", "초록", "검정");
            var first = product.addVariant(100, List.of(option.getOptionValues().get(0)));
            var second = product.addVariant(200, List.of(option.getOptionValues().get(1)));
            var third = product.addVariant(300, List.of(option.getOptionValues().get(2)));
            product.addVariant(400, List.of(option.getOptionValues().get(3)));
            product.deleteVariant(second);
            products.saveAndFlush(product);
            inventories.saveAndFlush(Inventory.of(first.getId(), 10, InventoryStatus.ACTIVE));
            inventories.saveAndFlush(Inventory.of(second.getId(), 10, InventoryStatus.ACTIVE));
            inventories.saveAndFlush(Inventory.of(third.getId(), 10, InventoryStatus.CLOSED));
            var item = OrderItem.of(second.getId(), product.getName(), "색상:파랑", 200, 2);
            var now = java.time.LocalDateTime.now();
            var order = com.ecommerce.project.order.internal.domain.Order.of(UUID.randomUUID(), seller.getId(), List.of(item), now, now.plusMinutes(10));
            em.persist(order);
            em.flush();
            return new long[]{seller.getId(), product.getId(), item.getId()};
        });
        // when
        deletion.execute(new DeleteProductCommand(ids[0], ids[1]));
        // then
        tx.executeWithoutResult(s -> {
            var product = products.findForChange(ids[1]).orElseThrow();
            assertThat(product.getStatus()).isEqualTo(ProductStatus.DELETED);
            assertThat(product.getVariants()).extracting(Variant::getStatus)
                    .containsExactly(VariantStatus.ACTIVE, VariantStatus.DELETED, VariantStatus.ACTIVE, VariantStatus.ACTIVE);
            assertThat(inventories.findAll()).extracting(Inventory::getStatus).containsOnly(InventoryStatus.CLOSED);
            var item = em.find(OrderItem.class, ids[2]);
            assertThat(item.getProductName()).isEqualTo("상품이름");
            assertThat(item.getUnitPrice()).isEqualTo(200);
            assertThat(item.getAmount()).isEqualTo(400);
            assertThat(item.getOptionCombination()).isEqualTo("색상:파랑");
            assertThat(product.getVariants().get(1).getOptionValues().getFirst().getName()).isEqualTo("파랑");
        });
        assertThatThrownBy(() -> creation.execute(new CreateProductCommand(ids[0], "상품이름", null)))
                .isInstanceOf(com.ecommerce.project.global.exception.BusinessException.class)
                .extracting("errorCode").isEqualTo(com.ecommerce.project.product.internal.exception.ProductErrorCode.PRODUCT_NAME_DUPLICATED);
    }
}
