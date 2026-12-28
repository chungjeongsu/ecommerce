package com.ecommerce.project.user.internal.persist;

import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.application.command.*;
import com.ecommerce.project.user.internal.application.usecase.*;
import com.ecommerce.project.user.internal.domain.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

@MySqlSpringBootTest
class WithdrawUserLockIntegrationTest {
    @Autowired UserRepository users;
    @Autowired RegisterUserUseCase register;
    @Autowired WithdrawUserUseCase withdraw;
    @Autowired PlatformTransactionManager manager;
    @Autowired JdbcTemplate jdbc;

    @Test @DisplayName("가입은 탈퇴 이메일 잠금에서 실제 대기하며 탈퇴 커밋 뒤 다른 역할 가입도 거부한다")
    void registrationCannotBypassWithdrawalHistory() throws Exception {
        // given
        var user = users.saveAndFlush(User.of("사용자", "register-race@domain", "$2a$10$" + "a".repeat(53), UserRole.BUYER));
        var changed = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var committing = pool.submit(() -> new TransactionTemplate(manager).executeWithoutResult(status -> {
                var account = users.findAllByEmailForUpdate(user.getEmail()).getFirst();
                account.withdraw();
                users.flush();
                changed.countDown();
                try { assertTrue(release.await(15, TimeUnit.SECONDS)); }
                catch (InterruptedException failure) { Thread.currentThread().interrupt(); throw new AssertionError(failure); }
            }));
            try {
                assertTrue(changed.await(10, TimeUnit.SECONDS));
                // when & then: lock timeout must happen before execute returns, not merely at commit.
                var returned = new java.util.concurrent.atomic.AtomicBoolean();
                assertThrows(org.springframework.dao.PessimisticLockingFailureException.class,
                        () -> new TransactionTemplate(manager).executeWithoutResult(status -> {
                            jdbc.execute("SET SESSION innodb_lock_wait_timeout = 1");
                            try {
                                register.execute(new RegisterUserCommand("판매자", user.getEmail(), "oldpass", UserRole.SELLER));
                                returned.set(true);
                            } finally { jdbc.execute("SET SESSION innodb_lock_wait_timeout = 50"); }
                        }));
                assertFalse(returned.get());
            } finally { release.countDown(); }
            committing.get(10, TimeUnit.SECONDS);
        }
        assertThrows(BusinessException.class, () -> register.execute(
                new RegisterUserCommand("판매자", user.getEmail(), "oldpass", UserRole.SELLER)));
        var persisted = users.findById(user.getId()).orElseThrow();
        assertEquals(UserStatus.WITHDRAWN, persisted.getStatus());
        assertEquals(user.getId(), persisted.getId());
        assertEquals(user.getPasswordHash(), persisted.getPasswordHash());
        assertEquals(user.getRole(), persisted.getRole());
        assertEquals(user.getEmail(), persisted.getEmail());
        assertEquals(1, jdbc.queryForObject("select count(*) from users where email = ?", Integer.class, user.getEmail()));
    }
}
