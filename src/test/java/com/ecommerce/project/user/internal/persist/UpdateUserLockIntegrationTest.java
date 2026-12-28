package com.ecommerce.project.user.internal.persist;

import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.application.command.UpdateUserCommand;
import com.ecommerce.project.user.internal.application.usecase.UpdateUserUseCase;
import com.ecommerce.project.user.internal.domain.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

@MySqlSpringBootTest
class UpdateUserLockIntegrationTest {
    @Autowired UserRepository users;
    @Autowired UpdateUserUseCase update;
    @Autowired PlatformTransactionManager manager;
    @Autowired JdbcTemplate jdbc;

    @Test @DisplayName("MySQL 변경 커밋 후 재조회하며 실패 트랜잭션은 이름과 다른 속성을 보존한다")
    void commitAndRollback() {
        // given
        var user = users.saveAndFlush(User.of("원래이름", "persist@domain", "$2a$10$" + "a".repeat(53), UserRole.SELLER));
        // when
        update.execute(new UpdateUserCommand(user.getId(), " 새이름 "));
        var committed = users.findById(user.getId()).orElseThrow();
        assertEquals("새이름", committed.getName());
        assertThrows(IllegalStateException.class, () -> new TransactionTemplate(manager).executeWithoutResult(status -> {
            update.execute(new UpdateUserCommand(user.getId(), "다른이름"));
            users.flush();
            throw new IllegalStateException("실패 롤백");
        }));
        // then
        var saved = users.findById(user.getId()).orElseThrow();
        assertEquals("새이름", saved.getName());
        assertEquals(user.getEmail(), saved.getEmail());
        assertEquals(user.getRole(), saved.getRole());
        assertEquals(user.getPasswordHash(), saved.getPasswordHash());
    }

    @Test @DisplayName("탈퇴의 이메일 잠금과 이름 변경은 실제 경합하며 탈퇴 후 늦은 변경은 거부한다")
    void withdrawalWins() throws Exception {
        // given
        var user = users.saveAndFlush(User.of("원래이름", "race@domain", "$2a$10$" + "a".repeat(53), UserRole.BUYER));
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?> withdrawal = executor.submit(() -> new TransactionTemplate(manager).executeWithoutResult(status -> {
                var account = users.findAllByEmailForUpdate(user.getEmail()).getFirst();
                account.withdraw();
                locked.countDown();
                try {
                    if (!release.await(15, TimeUnit.SECONDS)) throw new AssertionError("잠금 해제 장벽 시간초과");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(e);
                }
            }));
            try {
                assertTrue(locked.await(10, TimeUnit.SECONDS));
                // when & then: DB 잠금 시간초과 자체가 대기 관측이다. 잠금 없는 조회/저장은 성공해서 이 검증을 통과하지 못한다.
                var returnedBeforeCommit = new java.util.concurrent.atomic.AtomicBoolean();
                var failure = assertThrows(org.springframework.dao.PessimisticLockingFailureException.class,
                        () -> new TransactionTemplate(manager).executeWithoutResult(status -> {
                            jdbc.execute("SET SESSION innodb_lock_wait_timeout = 1");
                            try {
                                update.execute(new UpdateUserCommand(user.getId(), "새이름"));
                                returnedBeforeCommit.set(true);
                            } finally {
                                jdbc.execute("SET SESSION innodb_lock_wait_timeout = 50");
                            }
                        }));
                assertNotNull(failure.getCause());
                assertFalse(returnedBeforeCommit.get(), "변경용 조회에서 대기해야 하며 커밋 시 UPDATE 대기만으로 통과할 수 없다");
            } finally {
                release.countDown();
            }
            withdrawal.get(10, TimeUnit.SECONDS);
        }
        assertThrows(BusinessException.class, () -> update.execute(new UpdateUserCommand(user.getId(), "새이름")));
        var saved = users.findById(user.getId()).orElseThrow();
        assertEquals(UserStatus.WITHDRAWN, saved.getStatus());
        assertEquals("원래이름", saved.getName());
        assertEquals(user.getEmail(), saved.getEmail());
        assertEquals(user.getRole(), saved.getRole());
        assertEquals(user.getPasswordHash(), saved.getPasswordHash());
    }
}
