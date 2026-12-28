package com.ecommerce.project.user.internal.config;
import org.springframework.context.annotation.*;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import com.ecommerce.project.user.internal.persist.*;
@Configuration
@EnableConfigurationProperties(UserSessionProperties.class)
public class UserSessionConfig {
 @Bean UserSessionLock userSessionLock() { return new UserSessionLock(); }
 @Bean UserSessionRepository userSessionRepository(UserSessionLock locks, java.time.Clock clock) {
  var random=new java.security.SecureRandom();
  return new InMemoryUserSessionRepositoryImpl(locks,clock,() -> { byte[] bytes=new byte[32]; random.nextBytes(bytes); return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes); });
 }
}
