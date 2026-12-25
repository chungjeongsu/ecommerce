package com.ecommerce.project.user;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ecommerce.project.support.MySqlDataJpaTest;
import com.ecommerce.project.user.api.UserApi;
import com.ecommerce.project.user.api.request.AuthorizeBuyerReq;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import com.ecommerce.project.user.internal.application.UserApiImpl;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.persist.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

@MySqlDataJpaTest
@Import(UserApiImpl.class)
class AuthorizeBuyerApiIntegrationTest {
    @Autowired UserApi userApi;
    @Autowired UserRepository repository;
    @Autowired EntityManager entityManager;

    @Test
    @DisplayName("저장된 활성 구매자만 구매 권한을 가진다")
    void authorizes_only_active_buyers() {
        // given
        String hash = "$2a$10$" + "a".repeat(53);
        User buyer = repository.saveAndFlush(User.of("구매자", "buyer@example.com", hash, UserRole.BUYER));
        User seller = repository.saveAndFlush(User.of("판매자", "seller@example.com", hash, UserRole.SELLER));
        User withdrawn = User.of("탈퇴자", "withdrawn@example.com", hash, UserRole.BUYER);
        withdrawn.withdraw();
        repository.saveAndFlush(withdrawn);
        Long buyerId = buyer.getId();
        Long sellerId = seller.getId();
        Long withdrawnId = withdrawn.getId();
        entityManager.clear();

        // when & then
        assertTrue(userApi.authorizeBuyer(new AuthorizeBuyerReq(buyerId)).authorized());
        assertFalse(userApi.authorizeBuyer(new AuthorizeBuyerReq(sellerId)).authorized());
        assertFalse(userApi.authorizeBuyer(new AuthorizeBuyerReq(withdrawnId)).authorized());
        assertFalse(userApi.authorizeBuyer(new AuthorizeBuyerReq(Long.MAX_VALUE)).authorized());
        assertTrue(userApi.authorizeSeller(new AuthorizeSellerReq(sellerId)).authorized());
        assertFalse(userApi.authorizeSeller(new AuthorizeSellerReq(buyerId)).authorized());
    }
}
