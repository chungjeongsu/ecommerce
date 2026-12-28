package com.ecommerce.project.user;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ecommerce.project.support.MySqlDataJpaTest;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import com.ecommerce.project.user.internal.application.AuthorizeSellerApiImpl;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.persist.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

@MySqlDataJpaTest
@Import(AuthorizeSellerApiImpl.class)
class AuthorizeSellerApiIntegrationTest {
    @Autowired AuthorizeSellerApi sellerApi;
    @Autowired UserRepository repository;
    @Autowired EntityManager entityManager;

    @Test
    @DisplayName("저장된 활성 판매자만 판매 권한을 가진다")
    void authorizes_only_active_sellers() {
        // given
        String hash = "$2a$10$" + "a".repeat(53);
        User seller = repository.saveAndFlush(User.of("판매자", "seller@example.com", hash, UserRole.SELLER));
        User buyer = repository.saveAndFlush(User.of("구매자", "buyer@example.com", hash, UserRole.BUYER));
        User withdrawn = User.of("탈퇴자", "withdrawn@example.com", hash, UserRole.SELLER);
        withdrawn.withdraw();
        repository.saveAndFlush(withdrawn);
        Long sellerId = seller.getId();
        User withdrawnOther = User.of("탈퇴자", "other@example.com", hash, UserRole.BUYER);
        withdrawnOther.withdraw();
        repository.saveAndFlush(withdrawnOther);
        Long withdrawnOtherId = withdrawnOther.getId();
        Long buyerId = buyer.getId();
        Long withdrawnId = withdrawn.getId();
        entityManager.clear();

        // when & then
        assertFalse(sellerApi.execute(null).authorized());
        assertFalse(sellerApi.execute(new AuthorizeSellerReq(null)).authorized());
        assertFalse(sellerApi.execute(new AuthorizeSellerReq(withdrawnOtherId)).authorized());
        assertTrue(sellerApi.execute(new AuthorizeSellerReq(sellerId)).authorized());
        assertFalse(sellerApi.execute(new AuthorizeSellerReq(buyerId)).authorized());
        assertFalse(sellerApi.execute(new AuthorizeSellerReq(withdrawnId)).authorized());
        assertFalse(sellerApi.execute(new AuthorizeSellerReq(Long.MAX_VALUE)).authorized());
    }
}
