package com.ecommerce.project.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ecommerce.project.user.api.AuthorizeBuyerApi;
import com.ecommerce.project.user.api.AuthorizeSellerApi;
import com.ecommerce.project.user.api.request.AuthorizeBuyerReq;
import com.ecommerce.project.user.api.request.AuthorizeSellerReq;
import com.ecommerce.project.user.api.response.AuthorizeBuyerRes;
import com.ecommerce.project.user.api.response.AuthorizeSellerRes;
import com.ecommerce.project.user.internal.application.AuthorizeBuyerApiImpl;
import com.ecommerce.project.user.internal.application.AuthorizeSellerApiImpl;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.persist.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class UserAuthorizationApiContractTest {
    private final UserRepository repository = mock(UserRepository.class);
    private final AuthorizeBuyerApi buyerApi = new AuthorizeBuyerApiImpl(repository);
    private final AuthorizeSellerApi sellerApi = new AuthorizeSellerApiImpl(repository);

    @ParameterizedTest
    @CsvSource({"BUYER,false,true,false", "SELLER,false,false,true",
            "BUYER,true,false,false", "SELLER,true,false,false"})
    @DisplayName("활성 상태와 역할에 따라 공개 API의 권한 확인 결과를 반환한다")
    void authorizesActiveRole(UserRole role, boolean withdrawn, boolean buyer, boolean seller) {
        // given
        User user = User.of("사용자", "user@example.com", "$2a$10$" + "a".repeat(53), role);
        if (withdrawn) user.withdraw();
        when(repository.findById(10L)).thenReturn(Optional.of(user));
        // when
        AuthorizeBuyerRes buyerResult = buyerApi.execute(new AuthorizeBuyerReq(10L));
        AuthorizeSellerRes sellerResult = sellerApi.execute(new AuthorizeSellerReq(10L));
        // then
        assertEquals(buyer, buyerResult.authorized());
        assertEquals(seller, sellerResult.authorized());
    }

    @Test
    @DisplayName("요청 또는 사용자 ID가 없으면 조회 없이 권한을 거부한다")
    void rejectsNullInputWithoutLookup() {
        // when & then
        assertFalse(buyerApi.execute(null).authorized());
        assertFalse(sellerApi.execute(null).authorized());
        assertFalse(buyerApi.execute(new AuthorizeBuyerReq(null)).authorized());
        assertFalse(sellerApi.execute(new AuthorizeSellerReq(null)).authorized());
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("존재하지 않는 사용자는 두 공개 API에서 권한이 없다")
    void rejectsMissingUser() {
        // given
        when(repository.findById(10L)).thenReturn(Optional.empty());
        // when & then
        assertFalse(buyerApi.execute(new AuthorizeBuyerReq(10L)).authorized());
        assertFalse(sellerApi.execute(new AuthorizeSellerReq(10L)).authorized());
    }
}
