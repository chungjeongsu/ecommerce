package com.ecommerce.project.user.internal.config;

import com.ecommerce.project.user.internal.persist.InMemoryUserSessionRepositoryImpl;
import com.ecommerce.project.user.internal.persist.UserSessionLock;
import com.ecommerce.project.user.internal.persist.UserSessionRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.function.Supplier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(UserSessionProperties.class)
public class UserSessionConfig {

    @Bean
    UserSessionLock userSessionLock() {
        return new UserSessionLock();
    }

    @Bean
    UserSessionRepository userSessionRepository(final UserSessionLock locks, final Clock clock) {
        Supplier<String> sessionIdSupplier = createSessionIdSupplier();
        return new InMemoryUserSessionRepositoryImpl(locks, clock, sessionIdSupplier);
    }

    private Supplier<String> createSessionIdSupplier() {
        SecureRandom random = new SecureRandom();
        return () -> {
            byte[] bytes = new byte[32];
            random.nextBytes(bytes);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        };
    }
}
