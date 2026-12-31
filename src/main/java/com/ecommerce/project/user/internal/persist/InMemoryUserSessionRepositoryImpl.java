package com.ecommerce.project.user.internal.persist;

import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.exception.UserErrorCode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

public final class InMemoryUserSessionRepositoryImpl implements UserSessionRepository {

    private final Map<String, UserSessionRecord> sessions = new ConcurrentHashMap<>();
    private final Map<Long, Set<String>> byUser = new ConcurrentHashMap<>();
    private final Set<Long> blocked = ConcurrentHashMap.newKeySet();
    private final UserSessionLock locks;
    private final Clock clock;
    private final Supplier<String> sessionIdSupplier;

    public InMemoryUserSessionRepositoryImpl(
            final UserSessionLock locks,
            final Clock clock,
            final Supplier<String> sessionIdSupplier
    ) {
        this.locks = locks;
        this.clock = clock;
        this.sessionIdSupplier = sessionIdSupplier;
    }

    @Override
    public String issue(final long userId, final UserRole role) {
        return locks.withLock(userId, () -> {
            if (blocked.contains(userId)) {
                throw new BusinessException(UserErrorCode.UNAUTHENTICATED);
            }

            Instant now = clock.instant();
            removeExpiredSessions(userId, now);
            UserSessionRecord record = new UserSessionRecord(userId, role, now, now);

            String sessionId;
            do {
                sessionId = sessionIdSupplier.get();
            } while (sessions.putIfAbsent(sessionId, record) != null);

            byUser.computeIfAbsent(userId, key -> new HashSet<>()).add(sessionId);
            return sessionId;
        });
    }

    @Override
    public Optional<UserSessionRecord> authenticate(final String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return Optional.empty();
        }
        UserSessionRecord owner = sessions.get(sessionId);
        if (owner == null) {
            return Optional.empty();
        }

        return locks.withLock(owner.userId(), () -> {
            UserSessionRecord record = sessions.get(sessionId);
            Instant now = clock.instant();
            removeExpiredSessions(owner.userId(), now);

            if (record == null
                    || record.userId() != owner.userId()
                    || blocked.contains(owner.userId())
                    || isExpired(record, now)) {
                return Optional.empty();
            }

            UserSessionRecord refreshed = new UserSessionRecord(
                    record.userId(), record.role(), record.issuedAt(), now
            );
            sessions.put(sessionId, refreshed);
            return Optional.of(refreshed);
        });
    }

    @Override
    public void delete(final String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        UserSessionRecord owner = sessions.get(sessionId);
        if (owner == null) {
            return;
        }

        locks.withLock(owner.userId(), () -> {
            UserSessionRecord current = sessions.get(sessionId);
            if (current != null && current.userId() == owner.userId()) {
                sessions.remove(sessionId);
                Set<String> userSessionIds = byUser.get(owner.userId());
                if (userSessionIds != null) {
                    userSessionIds.remove(sessionId);
                    if (userSessionIds.isEmpty()) {
                        byUser.remove(owner.userId());
                    }
                }
            }
            return null;
        });
    }

    @Override
    public void deleteAll(final long userId) {
        locks.withLock(userId, () -> {
            Set<String> userSessionIds = byUser.get(userId);
            if (userSessionIds != null) {
                userSessionIds.forEach(sessions::remove);
            }
            byUser.remove(userId);
            blocked.remove(userId);
            return null;
        });
    }

    @Override
    public boolean block(final long userId) {
        return locks.withLock(userId, () -> !blocked.add(userId));
    }

    @Override
    public void restoreBlock(final long userId, final boolean previouslyBlocked) {
        locks.withLock(userId, () -> {
            if (previouslyBlocked) {
                blocked.add(userId);
            } else {
                blocked.remove(userId);
            }
            return null;
        });
    }

    private void removeExpiredSessions(final long userId, final Instant now) {
        Set<String> userSessionIds = byUser.get(userId);
        if (userSessionIds == null) {
            return;
        }

        userSessionIds.removeIf(sessionId -> {
            UserSessionRecord record = sessions.get(sessionId);
            if (record == null) {
                return true;
            }
            if (isExpired(record, now)) {
                sessions.remove(sessionId, record);
                return true;
            }
            return false;
        });

        if (userSessionIds.isEmpty()) {
            byUser.remove(userId);
        }
    }

    private boolean isExpired(final UserSessionRecord record, final Instant now) {
        return !now.isBefore(record.lastAccessAt().plus(Duration.ofMinutes(30)))
                || !now.isBefore(record.issuedAt().plus(Duration.ofHours(8)));
    }
}
