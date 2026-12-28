package com.ecommerce.project.user.internal.persist;

import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.application.command.ChangePasswordCommand;
import com.ecommerce.project.user.internal.application.usecase.ChangePasswordUseCase;
import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import com.ecommerce.project.user.internal.exception.UserErrorCode;
import java.sql.DriverManager;
import java.util.concurrent.*;
import javax.sql.DataSource;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

@MySqlSpringBootTest
class ChangePasswordLockIntegrationTest {
    @Autowired UserRepository users;
    @Autowired ChangePasswordUseCase change;
    @Autowired PasswordEncoder encoder;
    @Autowired PlatformTransactionManager manager;
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;

    @Test
    @DisplayName("동시 비밀번호 변경은 행 잠금 후 최신 해시를 읽어 오래된 현재 비밀번호를 401로 거부한다")
    void stalePasswordIsRejectedAfterObservedLockWait() throws Exception {
        // given
        var user = users.saveAndFlush(User.of("사용자", "password-race@domain", encoder.encode("oldpass1"), UserRole.BUYER));
        var changed = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var secondConnection = new CompletableFuture<Long>();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?> first = executor.submit(() -> new TransactionTemplate(manager).executeWithoutResult(status -> {
                change.execute(new ChangePasswordCommand(user.getId(), "oldpass1", "newpass1"));
                users.flush();
                changed.countDown();
                try {
                    if (!release.await(20, TimeUnit.SECONDS)) throw new AssertionError("커밋 장벽 시간초과");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(e);
                }
            }));
            assertTrue(changed.await(10, TimeUnit.SECONDS));
            Future<?> second = executor.submit(() -> new TransactionTemplate(manager).executeWithoutResult(status -> {
                secondConnection.complete(jdbc.queryForObject("SELECT CONNECTION_ID()", Long.class));
                change.execute(new ChangePasswordCommand(user.getId(), "oldpass1", "newpass2"));
            }));
            try {
                // when: 실제 두 번째 DB 연결의 행 잠금 대기를 관측한 후에만 첫 변경을 커밋한다.
                long connectionId = secondConnection.get(10, TimeUnit.SECONDS);
                String url;
                try (var connection = dataSource.getConnection()) {
                    url = connection.getMetaData().getURL();
                }
                try (var observer = DriverManager.getConnection(url, "root", "test");
                     var statement = observer.prepareStatement("SELECT COUNT(*) FROM information_schema.innodb_trx WHERE trx_mysql_thread_id = ? AND trx_state = 'LOCK WAIT'")) {
                    statement.setLong(1, connectionId);
                    boolean waiting = false;
                    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                    while (System.nanoTime() < deadline && !second.isDone()) {
                        try (var rows = statement.executeQuery()) {
                            rows.next();
                            if (rows.getInt(1) == 1) {
                                waiting = true;
                                break;
                            }
                        }
                    }
                    assertTrue(waiting, "두 번째 요청이 MySQL에서 잠금 대기해야 한다");
                    assertFalse(second.isDone());
                }
            } finally {
                release.countDown();
            }
            first.get(10, TimeUnit.SECONDS);
            // then
            var failure = assertThrows(ExecutionException.class, () -> second.get(10, TimeUnit.SECONDS));
            var business = assertInstanceOf(BusinessException.class, failure.getCause());
            assertEquals(UserErrorCode.UNAUTHENTICATED, business.getErrorCode());
            var saved = users.findById(user.getId()).orElseThrow();
            assertTrue(encoder.matches("newpass1", saved.getPasswordHash()));
            assertFalse(encoder.matches("oldpass1", saved.getPasswordHash()));
            assertFalse(encoder.matches("newpass2", saved.getPasswordHash()));
        } finally {
            release.countDown();
        }
    }
}
