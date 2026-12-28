package com.ecommerce.project.user.internal.application;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ecommerce.project.user.api.request.AuthorizeBuyerReq;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import com.ecommerce.project.user.api.response.AuthorizeSellerRes;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.domain.UserStatus;
import com.ecommerce.project.user.internal.persist.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class UserApiImplTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserApiImpl userApi = new UserApiImpl(userRepository);

    @Test
    @DisplayName("활성 판매자는 상품 관리 권한 확인에 성공한다")
    void active_seller_is_authorized() {
        // given
        User seller = mock(User.class);
        when(seller.getRole()).thenReturn(UserRole.SELLER);
        when(seller.getStatus()).thenReturn(UserStatus.ACTIVE);
        when(userRepository.findById(1L)).thenReturn(Optional.of(seller));

        // when
        AuthorizeSellerRes result = userApi.authorizeSeller(new AuthorizeSellerReq(1L));

        // then
        assertTrue(result.authorized());
    }

    @Test
    @DisplayName("판매자가 아니거나 활성 상태가 아니면 상품 관리 권한이 없다")
    void only_active_seller_is_authorized() {
        // given
        User buyer = mock(User.class);
        when(buyer.getRole()).thenReturn(UserRole.BUYER);
        when(buyer.getStatus()).thenReturn(UserStatus.ACTIVE);
        when(userRepository.findById(1L)).thenReturn(Optional.of(buyer));

        // when
        AuthorizeSellerRes result = userApi.authorizeSeller(new AuthorizeSellerReq(1L));

        // then
        assertFalse(result.authorized());
    }
    @Test
    @DisplayName("활성 구매자만 구매 권한을 가진다")
    void only_active_buyer_is_authorized() {
        // given
        String hash = "$2a$10$" + "a".repeat(53);
        User buyer = User.of("구매자", "buyer@example.com", hash, UserRole.BUYER);
        User seller = User.of("판매자", "seller@example.com", hash, UserRole.SELLER);
        User withdrawn = User.of("탈퇴자", "withdrawn@example.com", hash, UserRole.BUYER);
        withdrawn.withdraw();
        when(userRepository.findById(1L)).thenReturn(Optional.of(buyer));
        when(userRepository.findById(2L)).thenReturn(Optional.of(seller));
        when(userRepository.findById(3L)).thenReturn(Optional.of(withdrawn));
        when(userRepository.findById(4L)).thenReturn(Optional.empty());

        // when & then
        assertTrue(userApi.authorizeBuyer(new AuthorizeBuyerReq(1L)).authorized());
        assertFalse(userApi.authorizeBuyer(new AuthorizeBuyerReq(2L)).authorized());
        assertFalse(userApi.authorizeBuyer(new AuthorizeBuyerReq(3L)).authorized());
        assertFalse(userApi.authorizeBuyer(new AuthorizeBuyerReq(4L)).authorized());
        assertFalse(userApi.authorizeBuyer(new AuthorizeBuyerReq(null)).authorized());
        assertFalse(userApi.authorizeBuyer(null).authorized());
    }
}
