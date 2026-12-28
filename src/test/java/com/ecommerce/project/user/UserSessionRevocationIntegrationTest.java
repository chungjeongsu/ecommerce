package com.ecommerce.project.user;

import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.application.LoginUserUseCaseImpl;
import com.ecommerce.project.user.internal.application.WithdrawUserUseCaseImpl;
import com.ecommerce.project.user.internal.application.command.*;
import com.ecommerce.project.user.internal.application.usecase.*;
import com.ecommerce.project.user.internal.domain.*;
import com.ecommerce.project.user.internal.persist.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@MySqlSpringBootTest
class UserSessionRevocationIntegrationTest {
    @Autowired UserRepository users;
    @Autowired LoginUserUseCase login;
    @Autowired WithdrawUserUseCase withdraw;
    @Autowired UserSessionLock locks;
    @Autowired PasswordEncoder encoder;
    @MockitoSpyBean LoginUserUseCaseImpl authentication;
    @MockitoSpyBean WithdrawUserUseCaseImpl withdrawal;
    @MockitoSpyBean(name = "userSessionRepository") UserSessionRepository sessions;

    @Test @DisplayName("로그인이 먼저 DB 인증을 마쳐도 탈퇴는 발급까지 기다린 후 모든 장치를 삭제한다")
    void loginFirst() throws Exception {
        // given
        var user = users.saveAndFlush(User.of("사용자", "first@domain", encoder.encode("oldpass"), UserRole.BUYER));
        var old = sessions.issue(user.getId(), user.getRole());
        var authenticated = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        doAnswer(invocation -> {
            var result = invocation.callRealMethod();
            authenticated.countDown();
            await(release);
            return result;
        }).when(authentication).authenticate(eq(user.getId()), any());
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var signingIn = pool.submit(() -> login.execute(new LoginUserCommand(user.getEmail(), user.getRole(), "oldpass")));
            try {
                assertTrue(authenticated.await(10, TimeUnit.SECONDS));
                var withdrawing = pool.submit(() -> withdraw.execute(new WithdrawUserCommand(user.getId())));
                awaitQueued(user.getId(), 1);
                assertFalse(withdrawing.isDone());
                // when
                release.countDown();
                var issued = signingIn.get(10, TimeUnit.SECONDS);
                withdrawing.get(10, TimeUnit.SECONDS);
                // then
                assertTrue(sessions.authenticate(old).isEmpty());
                assertTrue(sessions.authenticate(issued.sessionId()).isEmpty());
                assertEquals(UserStatus.WITHDRAWN, users.findById(user.getId()).orElseThrow().getStatus());
            } finally { release.countDown(); }
        }
    }

    @Test @DisplayName("탈퇴 커밋 후 정리 대기 중 로그인 인증 로그아웃과 만료 정리는 공통 잠금 뒤에서 완료를 기다린다")
    void withdrawalFirst() throws Exception {
        // given
        var user = users.saveAndFlush(User.of("사용자", "withdraw-first@domain", encoder.encode("oldpass"), UserRole.BUYER));
        var cookie = sessions.issue(user.getId(), user.getRole());
        var committed = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        doAnswer(invocation -> {
            assertEquals(UserStatus.WITHDRAWN, users.findById(user.getId()).orElseThrow().getStatus());
            committed.countDown();
            await(release);
            return invocation.callRealMethod();
        }).when(sessions).deleteAll(user.getId());
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var withdrawing = pool.submit(() -> withdraw.execute(new WithdrawUserCommand(user.getId())));
            try {
                assertTrue(committed.await(10, TimeUnit.SECONDS));
                var signingIn = pool.submit(() -> login.execute(new LoginUserCommand(user.getEmail(), user.getRole(), "oldpass")));
                var authenticating = pool.submit(() -> sessions.authenticate(cookie));
                var loggingOut = pool.submit(() -> sessions.delete(cookie));
                awaitQueued(user.getId(), 3);
                assertFalse(signingIn.isDone());
                assertFalse(authenticating.isDone());
                assertFalse(loggingOut.isDone());
                // when
                release.countDown();
                withdrawing.get(10, TimeUnit.SECONDS);
                // then
                assertInstanceOf(BusinessException.class, assertThrows(ExecutionException.class,
                        () -> signingIn.get(10, TimeUnit.SECONDS)).getCause());
                assertTrue(authenticating.get(10, TimeUnit.SECONDS).isEmpty());
                loggingOut.get(10, TimeUnit.SECONDS);
                assertTrue(sessions.authenticate(cookie).isEmpty());
                assertEquals(user.getPasswordHash(), users.findById(user.getId()).orElseThrow().getPasswordHash());
            } finally { release.countDown(); }
        }
    }

    @Test @DisplayName("DB 트랜잭션 커밋 실패는 탈퇴를 롤백하고 두 장치 세션과 이전 차단 상태를 보존한다")
    void commitFailureKeepsSessions() {
        // given
        var user = users.saveAndFlush(User.of("사용자", "commit-fail@domain", encoder.encode("oldpass"), UserRole.BUYER));
        var first = sessions.issue(user.getId(), user.getRole());
        var second = sessions.issue(user.getId(), user.getRole());
        doAnswer(invocation -> {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void beforeCommit(boolean readOnly) { throw new IllegalStateException("commit failure"); }
            });
            return invocation.callRealMethod();
        }).when(withdrawal).withdraw(new WithdrawUserCommand(user.getId()));
        // when & then
        assertThrows(RuntimeException.class, () -> withdraw.execute(new WithdrawUserCommand(user.getId())));
        assertEquals(UserStatus.ACTIVE, users.findById(user.getId()).orElseThrow().getStatus());
        assertTrue(sessions.authenticate(first).isPresent());
        assertTrue(sessions.authenticate(second).isPresent());
    }

    @Test @DisplayName("DB 변경 후 예외는 탈퇴를 롤백하고 기존 세션을 보존한다")
    void rollbackKeepsSessions() {
        // given
        var user = users.saveAndFlush(User.of("사용자", "rollback@domain", encoder.encode("oldpass"), UserRole.BUYER));
        var first = sessions.issue(user.getId(), user.getRole());
        var second = sessions.issue(user.getId(), user.getRole());
        doAnswer(invocation -> {
            invocation.callRealMethod();
            users.flush();
            throw new IllegalStateException("DB failure after update");
        }).when(withdrawal).withdraw(new WithdrawUserCommand(user.getId()));
        // when & then
        assertThrows(IllegalStateException.class, () -> withdraw.execute(new WithdrawUserCommand(user.getId())));
        var saved = users.findById(user.getId()).orElseThrow();
        assertEquals(UserStatus.ACTIVE, saved.getStatus());
        assertEquals(user.getPasswordHash(), saved.getPasswordHash());
        assertEquals(user.getRole(), saved.getRole());
        assertTrue(sessions.authenticate(first).isPresent());
        assertTrue(sessions.authenticate(second).isPresent());
    }

    @Test @DisplayName("커밋 후 세션 정리 실패는 탈퇴 상태와 인증 차단을 유지하고 정리 재시도는 멱등하다")
    void cleanupFailureIsBlockedAndRetryable() {
        // given
        var user = users.saveAndFlush(User.of("사용자", "cleanup-fail@domain", encoder.encode("oldpass"), UserRole.BUYER));
        var first = sessions.issue(user.getId(), user.getRole());
        var second = sessions.issue(user.getId(), user.getRole());
        var other = users.saveAndFlush(User.of("타계정", "untouched@domain", encoder.encode("oldpass"), UserRole.SELLER));
        var otherCookie = sessions.issue(other.getId(), other.getRole());
        doThrow(new IllegalStateException("cleanup failure")).when(sessions).deleteAll(user.getId());
        // when & then
        assertThrows(IllegalStateException.class, () -> withdraw.execute(new WithdrawUserCommand(user.getId())));
        assertEquals(UserStatus.WITHDRAWN, users.findById(user.getId()).orElseThrow().getStatus());
        assertTrue(sessions.authenticate(first).isEmpty());
        assertTrue(sessions.authenticate(second).isEmpty());
        assertThrows(BusinessException.class, () -> sessions.issue(user.getId(), user.getRole()));
        assertTrue(sessions.authenticate(otherCookie).isPresent());
        doCallRealMethod().when(sessions).deleteAll(user.getId());
        sessions.deleteAll(user.getId());
        sessions.deleteAll(user.getId());
        assertTrue(sessions.authenticate(first).isEmpty());
        assertTrue(sessions.authenticate(second).isEmpty());
        assertTrue(sessions.authenticate(otherCookie).isPresent());
        assertFalse(((java.util.Map<?, ?>) ReflectionTestUtils.getField(sessions, "byUser")).containsKey(user.getId()));
        assertFalse(((java.util.Set<?>) ReflectionTestUtils.getField(sessions, "blocked")).contains(user.getId()));
        assertThrows(BusinessException.class, () -> login.execute(new LoginUserCommand(user.getEmail(), user.getRole(), "oldpass")));
    }

    private void awaitQueued(long userId, int count) {
        var striped = (ReentrantLock[]) ReflectionTestUtils.getField(locks, "locks");
        var lock = striped[Math.floorMod(Long.hashCode(userId), striped.length)];
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (lock.getQueueLength() < count && System.nanoTime() < deadline) Thread.onSpinWait();
        assertTrue(lock.getQueueLength() >= count, "실제 공통 잠금 대기열에 진입해야 한다");
    }

    private static void await(CountDownLatch latch) {
        try { assertTrue(latch.await(15, TimeUnit.SECONDS), "장벽 시간 초과"); }
        catch (InterruptedException failure) { Thread.currentThread().interrupt(); throw new AssertionError(failure); }
    }
}
