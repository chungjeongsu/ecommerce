package com.ecommerce.project.user.internal.persist;
import java.util.Optional;
import com.ecommerce.project.user.internal.domain.UserRole;
public interface UserSessionRepository {
 void delete(String sessionId);
 void deleteAll(long userId);
 String issue(long userId, UserRole role);
 Optional<UserSessionRecord> authenticate(String sessionId);
}
