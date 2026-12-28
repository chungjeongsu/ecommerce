package com.ecommerce.project.user;

import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.*;
import com.ecommerce.project.user.internal.persist.*;
import com.ecommerce.project.user.internal.presentation.request.ChangePasswordReq;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
@MySqlSpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "user.session.allowed-origins=https://shop.example")
class ChangePasswordApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired UserSessionRepository sessions;
    @Autowired PasswordEncoder encoder;

    @ParameterizedTest @ValueSource(strings = {"newpass", "newpass8"})
    @DisplayName("본인 비밀번호만 변경하고 기존 두 장치 세션을 유지하며 새 비밀번호로만 로그인한다")
    void changesOwnPasswordAndKeepsSessions(String password) throws Exception {
        // given
        var user = users.saveAndFlush(User.of("사용자", "own@domain", encoder.encode("oldpass"), UserRole.BUYER));
        var other = users.saveAndFlush(User.of("타계정", "other@domain", encoder.encode("oldpass"), UserRole.BUYER));
        var current = new Cookie("ECOMMERCE_SESSION", sessions.issue(user.getId(), user.getRole()));
        var device = new Cookie("ECOMMERCE_SESSION", sessions.issue(user.getId(), user.getRole()));
        // when
        mvc.perform(patch("/users/me/password").cookie(current).header("Origin", "https://shop.example")
                .contentType("application/json").content("""
                {"currentPassword":"oldpass","newPassword":"%s","userId":%d}
                """.formatted(password, other.getId())))
                .andExpect(status().isNoContent()).andExpect(content().string(""))
                .andExpect(header().doesNotExist("Set-Cookie"));
        // then
        assertTrue(encoder.matches(password, users.findById(user.getId()).orElseThrow().getPasswordHash()));
        assertEquals(other.getPasswordHash(), users.findById(other.getId()).orElseThrow().getPasswordHash());
        for (var cookie : new Cookie[]{current, device}) {
            mvc.perform(get("/users/me").cookie(cookie)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.passwordHash").doesNotExist()).andExpect(jsonPath("$.password").doesNotExist());
        }
        for (String candidate : new String[]{"oldpass", password}) {
            mvc.perform(post("/auth/login").header("Origin", "https://shop.example").contentType("application/json")
                    .content("""
                    {"email":"own@domain","password":"%s","role":"BUYER"}
                    """.formatted(candidate)))
                    .andExpect(status().is(candidate.equals(password) ? 200 : 401))
                    .andExpect(jsonPath("$.passwordHash").doesNotExist()).andExpect(jsonPath("$.password").doesNotExist());
        }
    }

    @Test @DisplayName("불일치 입력 오류 미인증 탈퇴 Origin 위반 시 해시와 타 계정을 보존한다")
    void rejectsInvalidRequests(org.springframework.boot.test.system.CapturedOutput output) throws Exception {
        // given
        var user = users.saveAndFlush(User.of("사용자", "invalid@domain", encoder.encode("oldpass"), UserRole.BUYER));
        var other = users.saveAndFlush(User.of("타계정", "other@domain", encoder.encode("otherpw"), UserRole.SELLER));
        var cookie = new Cookie("ECOMMERCE_SESSION", sessions.issue(user.getId(), user.getRole()));
        String valid = "{\"currentPassword\":\"oldpass\",\"newPassword\":\"newpass\"}";
        // when & then
        for (String body : new String[]{"{}", "{\"currentPassword\":null,\"newPassword\":\"newpass\"}",
                "{\"currentPassword\":\"oldpass\",\"newPassword\":null}",
                "{\"currentPassword\":\"oldpass\",\"newPassword\":\"123456\"}",
                "{\"currentPassword\":\"oldpass\",\"newPassword\":\"123456789\"}",
                "{\"currentPassword\":\"oldpass\",\"newPassword\":\"       \"}", "{"}) {
            mvc.perform(patch("/users/me/password").cookie(cookie).header("Origin", "https://shop.example")
                    .contentType("application/json").content(body)).andExpect(status().isBadRequest());
            assertEquals(user.getPasswordHash(), users.findById(user.getId()).orElseThrow().getPasswordHash());
        }
        var failure = mvc.perform(patch("/users/me/password").cookie(cookie).header("Origin", "https://shop.example")
                .contentType("application/json").content(valid.replace("oldpass", "wrongpw")))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        assertFalse(failure.contains("wrongpw"));
        assertFalse(failure.contains(user.getPasswordHash()));
        mvc.perform(patch("/users/me/password").header("Origin", "https://shop.example").contentType("application/json").content(valid))
                .andExpect(status().isUnauthorized());
        for (String origin : new String[]{"", "https://evil.example"}) {
            var request = patch("/users/me/password").cookie(cookie).contentType("application/json").content(valid);
            if (!origin.isEmpty()) request.header("Origin", origin);
            mvc.perform(request).andExpect(status().isForbidden());
        }
        user.withdraw();
        users.saveAndFlush(user);
        mvc.perform(patch("/users/me/password").cookie(cookie).header("Origin", "https://shop.example")
                .contentType("application/json").content(valid)).andExpect(status().isUnauthorized());
        assertEquals(user.getPasswordHash(), users.findById(user.getId()).orElseThrow().getPasswordHash());
        assertEquals(other.getPasswordHash(), users.findById(other.getId()).orElseThrow().getPasswordHash());
        assertFalse(new ChangePasswordReq("oldpass", "newpass").toString().contains("oldpass"));
        assertFalse(new ChangePasswordReq("oldpass", "newpass").toString().contains("newpass"));
        for (String secret : new String[]{"oldpass", "newpass", "wrongpw", user.getPasswordHash(), other.getPasswordHash()}) {
            assertFalse(output.getAll().contains(secret));
        }
    }
    @Test @DisplayName("직접 UseCase 호출도 Command와 필수 필드를 실제 메서드 검증으로 거부한다")
    void validatesCommand() {
        // given
        var change = changePassword;
        // when & then
        assertThrows(jakarta.validation.ConstraintViolationException.class, () -> change.execute(null));
        for (var command : java.util.List.of(
                new com.ecommerce.project.user.internal.application.command.ChangePasswordCommand(null, "oldpass", "newpass"),
                new com.ecommerce.project.user.internal.application.command.ChangePasswordCommand(1L, null, "newpass"),
                new com.ecommerce.project.user.internal.application.command.ChangePasswordCommand(1L, "oldpass", null),
                new com.ecommerce.project.user.internal.application.command.ChangePasswordCommand(1L, "oldpass", "123456"),
                new com.ecommerce.project.user.internal.application.command.ChangePasswordCommand(1L, "oldpass", "123456789"))) {
            assertThrows(jakarta.validation.ConstraintViolationException.class, () -> change.execute(command));
        }
    }
    @Autowired com.ecommerce.project.user.internal.application.usecase.ChangePasswordUseCase changePassword;

}
