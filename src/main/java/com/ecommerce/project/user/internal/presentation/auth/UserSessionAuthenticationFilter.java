package com.ecommerce.project.user.internal.presentation.auth;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.application.command.ResolveUserSessionCommand;
import com.ecommerce.project.user.internal.application.usecase.ResolveUserSessionUseCase;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

public class UserSessionAuthenticationFilter extends OncePerRequestFilter {

    private final ResolveUserSessionUseCase resolveUserSessionUseCase;
    private final UserSessionCookie userSessionCookie;
    private final HandlerExceptionResolver exceptionResolver;

    public UserSessionAuthenticationFilter(
            final ResolveUserSessionUseCase resolveUserSessionUseCase,
            final UserSessionCookie userSessionCookie,
            final HandlerExceptionResolver exceptionResolver) {
        this.resolveUserSessionUseCase = resolveUserSessionUseCase;
        this.userSessionCookie = userSessionCookie;
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected boolean shouldNotFilter(final HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        boolean requiresAuthentication = path.equals("/users/me") || path.startsWith("/users/me/");
        return !requiresAuthentication || request.getMethod().equals("OPTIONS");
    }

    @Override
    protected void doFilterInternal(
            final HttpServletRequest request,
            final HttpServletResponse response,
            final FilterChain chain) throws ServletException, IOException {
        try {
            var user = resolveUserSessionUseCase.execute(
                    new ResolveUserSessionCommand(userSessionCookie.extract(request)));
            request.setAttribute(AuthenticatedUser.ATTRIBUTE, new AuthenticatedUser(user.userId(), user.role()));
        } catch (BusinessException exception) {
            exceptionResolver.resolveException(request, response, null, exception);
            return;
        }
        chain.doFilter(request, response);
    }
}
