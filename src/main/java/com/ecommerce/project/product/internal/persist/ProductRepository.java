package com.ecommerce.project.product.internal.persist;

import com.ecommerce.project.product.internal.domain.Product;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<Product, Long> {
    Optional<Product> findBySellerIdAndName(Long sellerId, String name);

    boolean existsBySellerIdAndNameAndIdNot(Long sellerId, String name, Long productId);

    @Query("""
               select distinct product
               from Product product
               left join fetch product.options options
               where product.id = :productId
               """)
    Optional<Product> findForChange(@Param("productId") Long productId);

    @Query("""
               select product
               from Product product
               join product.variants variant
               where variant.id = :variantId
               """)
    Optional<Product> findByVariantIdForChange(@Param("variantId") Long variantId);

    @Query("select product from Product product join product.variants variant where variant.id = :variantId")
    Optional<Product> findByVariantId(@Param("variantId") Long variantId);
}
