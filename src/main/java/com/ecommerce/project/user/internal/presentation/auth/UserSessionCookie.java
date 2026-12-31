package com.ecommerce.project.user.internal.presentation.auth;

import com.ecommerce.project.user.internal.config.UserSessionProperties;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;

@RequiredArgsConstructor
public class UserSessionCookie {

    private final UserSessionProperties properties;

    public String extract(final HttpServletRequest request) {
        if (request.getCookies() == null) {
            return null;
        }
        String sessionId = null;
        for (var cookie : request.getCookies()) {
            if (cookie.getName().equals(properties.cookieName())) {
                if (sessionId != null) {
                    return null;
                }
                sessionId = cookie.getValue();
            }
        }
        return sessionId;
    }

    public String issue(final String sessionId) {
        return cookie(sessionId, 28800);
    }

    public String delete() {
        return cookie("", 0);
    }

    private String cookie(final String sessionId, final long maxAgeSeconds) {
        return ResponseCookie.from(properties.cookieName(), sessionId)
                .path("/")
                .httpOnly(true)
                .secure(true)
                .sameSite("Strict")
                .maxAge(maxAgeSeconds)
                .build()
                .toString();
    }
}
