package com.ecommerce.project.product.internal.persist;

import com.ecommerce.project.product.internal.domain.Product;
import java.util.Optional;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<Product, Long>, ProductLockRepository {
    Optional<Product> findBySellerIdAndName(Long sellerId, String name);

    boolean existsBySellerIdAndNameAndIdNot(Long sellerId, String name, Long productId);

    // These lookups precede Inventory locks; caller changes must remain pending.
    @QueryHints(@QueryHint(name = "org.hibernate.flushMode", value = "COMMIT"))
    @Query(value = "select product_id from product where product_id = :productId for update", nativeQuery = true)
    Optional<Long> lockRootId(@Param("productId") Long productId);

    @QueryHints(@QueryHint(name = "org.hibernate.flushMode", value = "COMMIT"))
    @Query("select p.id from Product p join p.variants v where v.id = :variantId")
    Optional<Long> findProductIdByVariantId(@Param("variantId") Long variantId);

    default Optional<Product> findByVariantIdForChange(Long variantId) {
        return findProductIdByVariantId(variantId).flatMap(this::findForChange);
    }

    @Query("select product from Product product join product.variants variant where variant.id = :variantId")
    Optional<Product> findByVariantId(@Param("variantId") Long variantId);
}
