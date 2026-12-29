package com.ecommerce.project.user;

import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.*;
import com.ecommerce.project.user.internal.persist.*;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@MySqlSpringBootTest
@AutoConfigureMockMvc
class GetCurrentUserApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired UserSessionRepository sessions;

    @Test @DisplayName("각 Cookie는 본인만 조회하며 쿼리 헤더 Body의 타인 식별자는 영향을 주지 않는다")
    void onlyCookieDeterminesIdentity() throws Exception {
        // given
        var a = users.saveAndFlush(User.of("사용자A", "a@domain", "$2a$10$" + "a".repeat(53), UserRole.BUYER));
        var b = users.saveAndFlush(User.of("사용자B", "b@domain", "$2a$10$" + "b".repeat(53), UserRole.SELLER));
        String cookieA = sessions.issue(a.getId(), a.getRole());
        String cookieB = sessions.issue(b.getId(), b.getRole());
        // when & then
        for (var user : new User[]{a, b}) {
            String session = user == a ? cookieA : cookieB;
            mvc.perform(get("/users/me").cookie(new Cookie("ECOMMERCE_SESSION", session)))
                    .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.userId").value(user.getId()))
                    .andExpect(jsonPath("$.name").value(user.getName()))
                    .andExpect(jsonPath("$.email").value(user.getEmail()))
                    .andExpect(jsonPath("$.role").value(user.getRole().name()))
                    .andExpect(jsonPath("$.status").value("ACTIVE"))
                    .andExpect(jsonPath("$", aMapWithSize(5)))
                    .andExpect(content().string(not(containsString(session))))
                    .andExpect(content().string(not(containsString(user.getPasswordHash()))));
        }
        mvc.perform(get("/users/me").cookie(new Cookie("ECOMMERCE_SESSION", cookieA))
                .param("userId", b.getId().toString()).header("userId", b.getId()).header("X-User-Id", b.getId())
                .contentType("application/json").content("{\"userId\":" + b.getId() + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.userId").value(a.getId()))
                .andExpect(jsonPath("$.email").value(a.getEmail()));
    }

    @SuppressWarnings("unchecked")
    @Test @DisplayName("누락 빈값 미등록 만료 Cookie는 모두 401을 반환한다")
    void invalidCookies() throws Exception {
        // given
        String expired = sessions.issue(90001, UserRole.BUYER);
        var records = (Map<String, UserSessionRecord>) ReflectionTestUtils.getField(sessions, "sessions");
        var old = Instant.now().minusSeconds(28801);
        records.put(expired, new UserSessionRecord(90001, UserRole.BUYER, old, old));
        // when & then
        for (String id : new String[]{null, "", "unknown", expired}) {
            var request = get("/users/me");
            if (id != null) request.cookie(new Cookie("ECOMMERCE_SESSION", id));
            mvc.perform(request).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$", aMapWithSize(1))).andExpect(jsonPath("$.message").value("인증에 실패했습니다."));
        }
    }

    @Test @DisplayName("탈퇴 후 전체 세션 삭제 전에도 업무 계정 조회가 401을 반환한다")
    void withdrawnAccount() throws Exception {
        // given
        var user = users.saveAndFlush(User.of("사용자", "withdrawn@domain", "$2a$10$" + "a".repeat(53), UserRole.BUYER));
        String id = sessions.issue(user.getId(), user.getRole());
        user.withdraw();
        users.saveAndFlush(user);
        assertTrue(sessions.authenticate(id).isPresent());
        // when & then
        mvc.perform(get("/users/me").cookie(new Cookie("ECOMMERCE_SESSION", id)))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$", aMapWithSize(1)));
    }

    @Test @DisplayName("세션이 유효해도 삭제된 계정 조회는 401을 반환한다")
    void deletedAccount() throws Exception {
        // given
        var user = users.saveAndFlush(User.of("사용자", "deleted@domain", "$2a$10$" + "a".repeat(53), UserRole.BUYER));
        String id = sessions.issue(user.getId(), user.getRole());
        users.deleteById(user.getId());
        users.flush();
        // when & then
        mvc.perform(get("/users/me").cookie(new Cookie("ECOMMERCE_SESSION", id)))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$", aMapWithSize(1)));
    }
}
