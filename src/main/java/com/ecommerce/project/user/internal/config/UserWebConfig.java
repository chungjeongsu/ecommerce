package com.ecommerce.project.user.internal.config;

import com.ecommerce.project.user.internal.application.usecase.ResolveUserSessionUseCase;
import com.ecommerce.project.user.internal.presentation.auth.CurrentUserArgumentResolver;
import com.ecommerce.project.user.internal.presentation.auth.UserSessionAuthenticationFilter;
import com.ecommerce.project.user.internal.presentation.auth.UserSessionCookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@EnableConfigurationProperties(UserSessionProperties.class)
public class UserWebConfig implements WebMvcConfigurer {

    private final UserSessionProperties properties;

    public UserWebConfig(final UserSessionProperties properties) {
        this.properties = properties;
    }

    @Bean
    UserSessionCookie userSessionCookie(final UserSessionProperties properties) {
        return new UserSessionCookie(properties);
    }

    @Bean
    FilterRegistrationBean<UserSessionAuthenticationFilter> userAuthentication(
            @Lazy
            final ResolveUserSessionUseCase resolveUserSession,
            final UserSessionCookie sessionCookie,
            @Lazy
            @Qualifier("handlerExceptionResolver")
            final HandlerExceptionResolver exceptionResolver
    ) {
        UserSessionAuthenticationFilter filter = new UserSessionAuthenticationFilter(
                resolveUserSession, sessionCookie, exceptionResolver);
        FilterRegistrationBean<UserSessionAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.addUrlPatterns("/*");
        registration.setOrder(10);
        return registration;
    }

    @Override
    public void addArgumentResolvers(final List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new CurrentUserArgumentResolver());
    }

    @Override
    public void addCorsMappings(final CorsRegistry registry) {
        for (String path : List.of("/users/**", "/auth/**")) {
            registry.addMapping(path)
                    .allowedOrigins(properties.allowedOrigins().toArray(String[]::new))
                    .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                    .allowCredentials(true);
        }
    }

    @Override
    public void addInterceptors(final InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(
                    final HttpServletRequest request,
                    final HttpServletResponse response,
                    final Object handler
            ) throws Exception {
                if (List.of("GET", "HEAD", "OPTIONS").contains(request.getMethod())) {
                    return true;
                }

                String origin = request.getHeader("Origin");
                if (origin == null || !properties.allowedOrigins().contains(origin)) {
                    response.setStatus(403);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"message\":\"허용되지 않은 Origin입니다.\"}");
                    return false;
                }
                return true;
            }
        }).addPathPatterns("/users/me", "/users/me/**", "/auth/**");
    }
}
