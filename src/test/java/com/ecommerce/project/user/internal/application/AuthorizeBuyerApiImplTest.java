package com.ecommerce.project.user.internal.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.ecommerce.project.user.api.request.AuthorizeBuyerReq;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.domain.UserStatus;
import com.ecommerce.project.user.internal.persist.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AuthorizeBuyerApiImplTest {
    private final UserRepository repository = mock(UserRepository.class);
    private final AuthorizeBuyerApiImpl api = new AuthorizeBuyerApiImpl(repository);

    @Test
    @DisplayName("활성 구매자는 권한이 있다")
    void activeBuyer() {
        // given
        User user = mock(User.class);
        when(user.getRole()).thenReturn(UserRole.BUYER);
        when(user.getStatus()).thenReturn(UserStatus.ACTIVE);
        when(repository.findById(1L)).thenReturn(Optional.of(user));
        // when
        var result = api.execute(new AuthorizeBuyerReq(1L));
        // then
        assertTrue(result.authorized());
    }

    @Test
    @DisplayName("판매자는 구매자 권한이 없다")
    void seller() {
        // given
        User user = mock(User.class);
        when(user.getRole()).thenReturn(UserRole.SELLER);
        when(user.getStatus()).thenReturn(UserStatus.ACTIVE);
        when(repository.findById(1L)).thenReturn(Optional.of(user));
        // when
        var result = api.execute(new AuthorizeBuyerReq(1L));
        // then
        assertFalse(result.authorized());
    }

    @Test
    @DisplayName("탈퇴한 구매자는 권한이 없다")
    void withdrawnBuyer() {
        // given
        User user = mock(User.class);
        when(user.getRole()).thenReturn(UserRole.BUYER);
        when(user.getStatus()).thenReturn(UserStatus.WITHDRAWN);
        when(repository.findById(1L)).thenReturn(Optional.of(user));
        // when
        var result = api.execute(new AuthorizeBuyerReq(1L));
        // then
        assertFalse(result.authorized());
    }

    @Test
    @DisplayName("존재하지 않는 사용자는 권한이 없다")
    void missingUser() {
        // given
        when(repository.findById(1L)).thenReturn(Optional.empty());
        // when
        var result = api.execute(new AuthorizeBuyerReq(1L));
        // then
        assertFalse(result.authorized());
    }

    @Test
    @DisplayName("DB 조회 장애는 권한 거부로 숨기지 않고 전파한다")
    void databaseFailure() {
        // given
        RuntimeException failure = new RuntimeException("database unavailable");
        when(repository.findById(1L)).thenThrow(failure);
        // when & then
        assertSame(failure, assertThrows(RuntimeException.class,
                () -> api.execute(new AuthorizeBuyerReq(1L))));
    }

    @Test
    @DisplayName("요청이나 사용자 ID가 없으면 권한이 없다")
    void invalidRequest() {
        // when & then
        assertFalse(api.execute(null).authorized());
        assertFalse(api.execute(new AuthorizeBuyerReq(null)).authorized());
        verifyNoInteractions(repository);
    }
}
