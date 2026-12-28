package com.ecommerce.project.user.internal.application;

import com.ecommerce.project.user.api.AuthorizeBuyerApi;
import com.ecommerce.project.user.api.request.AuthorizeBuyerReq;
import com.ecommerce.project.user.api.response.AuthorizeBuyerRes;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.domain.UserStatus;
import com.ecommerce.project.user.internal.persist.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthorizeBuyerApiImpl implements AuthorizeBuyerApi {
    private final UserRepository userRepository;

    @Override
    public AuthorizeBuyerRes execute(final AuthorizeBuyerReq request) {
        if (request == null || request.userId() == null) {
            return new AuthorizeBuyerRes(false);
        }
        return new AuthorizeBuyerRes(userRepository.findById(request.userId())
                .map(user -> user.getRole() == UserRole.BUYER && user.getStatus() == UserStatus.ACTIVE)
                .orElse(false));
    }
}
