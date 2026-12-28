package com.ecommerce.project.user;
import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.application.command.RegisterUserCommand;
import com.ecommerce.project.user.internal.application.usecase.RegisterUserUseCase;
import com.ecommerce.project.user.internal.domain.*;
import com.ecommerce.project.user.internal.persist.UserRepository;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@MySqlSpringBootTest
@AutoConfigureMockMvc
class RegisterUserApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired RegisterUserUseCase register;
    @Autowired PasswordEncoder encoder;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;

    @Test @DisplayName("구매자와 판매자로 가입하며 인증 정보나 쿠키를 반환하지 않는다")
    void registration_contract() throws Exception {
        // given
        String email = "User@domain";
        // when & then
        for (UserRole role : UserRole.values()) {
            mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON).content("""
                    {"name":" 사용자 ","email":"%s","password":"1234567","role":"%s"}
                    """.formatted(email, role)))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.userId").isNumber())
                    .andExpect(jsonPath("$.name").value("사용자")).andExpect(jsonPath("$.email").value(email))
                    .andExpect(jsonPath("$.role").value(role.name())).andExpect(jsonPath("$.status").value("ACTIVE"))
                    .andExpect(jsonPath("$.password").doesNotExist()).andExpect(jsonPath("$.passwordHash").doesNotExist())
                    .andExpect(header().doesNotExist("Set-Cookie"));
        }
        assertTrue(users.findAll().stream().allMatch(user -> encoder.matches("1234567", user.getPasswordHash())));
        mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"사용자","email":"User@domain","password":"1234567","role":"BUYER"}
                """)).andExpect(status().isConflict());
    }

    @ParameterizedTest @ValueSource(strings = {"{}", "{\"name\":\"사용자\",\"email\":\"a@b\",\"password\":\"123456\",\"role\":\"BUYER\"}",
            "{\"name\":\"사용자\",\"email\":\"a@b\",\"password\":\"123456789\",\"role\":\"BUYER\"}",
            "{\"name\":\"사용자\",\"email\":\"a@b\",\"password\":\"1234567\",\"role\":\"ADMIN\"}",
            "{\"name\":\"사용자\",\"email\":\"a @b\",\"password\":\"1234567\",\"role\":\"BUYER\"}"})
    @DisplayName("누락값과 잘못된 역할 및 비밀번호 길이는 400이다")
    void invalid_request(String json) throws Exception {
        // given & when & then
        mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isBadRequest());
        assertEquals(0, users.count());
    }

    @ParameterizedTest @ValueSource(ints = {6,7,8,9})
    @DisplayName("직접 호출하는 Command도 실제 메서드 검증으로 비밀번호 길이를 제한한다")
    void command_validation(int length) {
        // given
        var command = new RegisterUserCommand("사용자", "a@b", "a".repeat(length), UserRole.BUYER);
        // when & then
        if (length == 7 || length == 8) assertEquals(UserStatus.ACTIVE, register.execute(command).status());
        else assertThrows(ConstraintViolationException.class, () -> register.execute(command));
        assertFalse(command.toString().contains(command.password()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "가", "가나다라마바사"})
    @DisplayName("유효하지 않은 가입 이름은 400이며 계정을 저장하지 않는다")
    void invalid_name(String name) throws Exception {
        // given
        String json = """
                {"name":"%s","email":"name@domain","password":"1234567","role":"BUYER"}
                """.formatted(name);
        // when & then
        mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isString());
        assertEquals(0, users.count());
    }

    @Test
    @DisplayName("이메일 대소문자가 다르면 같은 역할로 가입할 수 있다")
    void email_case_is_preserved() {
        // given
        var upper = new RegisterUserCommand("사용자", "User@domain", "1234567", UserRole.BUYER);
        var lower = new RegisterUserCommand("사용자", "user@domain", "1234567", UserRole.BUYER);
        // when
        var first = register.execute(upper);
        var second = register.execute(lower);
        // then
        assertNotEquals(first.userId(), second.userId());
        assertEquals("User@domain", first.email());
        assertEquals("user@domain", second.email());
        assertEquals(2, users.count());
    }

    @Test
    @DisplayName("Command 또는 필수 값이 없으면 실제 메서드 검증으로 저장 전에 거부한다")
    void missing_command_values() {
        // given
        var missingName = new RegisterUserCommand(null, "a@b", "1234567", UserRole.BUYER);
        var missingEmail = new RegisterUserCommand("사용자", null, "1234567", UserRole.BUYER);
        var missingPassword = new RegisterUserCommand("사용자", "a@b", null, UserRole.BUYER);
        var missingRole = new RegisterUserCommand("사용자", "a@b", "1234567", null);
        // when & then
        assertThrows(ConstraintViolationException.class, () -> register.execute(null));
        for (var command : java.util.List.of(missingName, missingEmail, missingPassword, missingRole)) {
            assertThrows(ConstraintViolationException.class, () -> register.execute(command));
        }
        assertEquals(0, users.count());
    }

    @Test @DisplayName("탈퇴한 이메일은 다른 역할로도 다시 가입할 수 없다")
    void withdrawn_email_conflict() throws Exception {
        // given
        User user = User.of("사용자", "a@b", encoder.encode("1234567"), UserRole.BUYER);
        user.withdraw();
        users.saveAndFlush(user);
        // when & then
        mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"판매자","email":"a@b","password":"12345678","role":"SELLER"}
                """)).andExpect(status().isConflict());
        assertEquals(1, users.count());
    }
    @Test @DisplayName("같은 이메일과 역할의 동시 가입은 하나만 저장하고 나머지는 중복으로 거절한다")
    void concurrent_registration() throws Exception {
        // given
        var start = new java.util.concurrent.CountDownLatch(1);
        var ready = new java.util.concurrent.CountDownLatch(2);
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Boolean> attempt = () -> {
                ready.countDown();
                assertTrue(start.await(10, java.util.concurrent.TimeUnit.SECONDS));
                try {
                    register.execute(new RegisterUserCommand("사용자", "race@domain", "1234567", UserRole.BUYER));
                    return true;
                } catch (com.ecommerce.project.global.exception.BusinessException exception) {
                    assertEquals(com.ecommerce.project.user.internal.exception.UserErrorCode.DUPLICATE_USER, exception.getErrorCode());
                    return false;
                }
            };
            var first = executor.submit(attempt);
            var second = executor.submit(attempt);
            // when
            assertTrue(ready.await(10, java.util.concurrent.TimeUnit.SECONDS));
            start.countDown();
            boolean firstSucceeded = first.get(20, java.util.concurrent.TimeUnit.SECONDS);
            boolean secondSucceeded = second.get(20, java.util.concurrent.TimeUnit.SECONDS);
            // then
            assertNotEquals(firstSucceeded, secondSucceeded);
            assertEquals(1, users.count());
        }
    }
    @Test @DisplayName("탈퇴 트랜잭션과 경합한 가입은 잠금 해제 후 탈퇴 상태를 확인한다")
    void registration_observes_concurrent_withdrawal() throws Exception {
        // given
        users.saveAndFlush(User.of("구매자", "withdraw@domain", encoder.encode("1234567"), UserRole.BUYER));
        var started = new java.util.concurrent.CountDownLatch(1);
        try (var executor = java.util.concurrent.Executors.newSingleThreadExecutor()) {
            var transaction = new org.springframework.transaction.support.TransactionTemplate(transactions);
            java.util.concurrent.Future<?> pending = transaction.execute(status -> {
                var locked = users.findAllByEmailForUpdate("withdraw@domain");
                var registration = executor.submit(() -> {
                    started.countDown();
                    return assertThrows(com.ecommerce.project.global.exception.BusinessException.class,
                            () -> register.execute(new RegisterUserCommand("판매자", "withdraw@domain", "1234567", UserRole.SELLER)));
                });
                // when
                try {
                    assertTrue(started.await(10, java.util.concurrent.TimeUnit.SECONDS));
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }
                locked.forEach(User::withdraw);
                return registration;
            });
            // then
            var exception = (com.ecommerce.project.global.exception.BusinessException) pending.get(20, java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(com.ecommerce.project.user.internal.exception.UserErrorCode.WITHDRAWN_EMAIL, exception.getErrorCode());
            assertEquals(1, users.count());
        }
    }
}
