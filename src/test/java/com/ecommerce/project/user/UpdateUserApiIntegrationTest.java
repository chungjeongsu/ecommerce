package com.ecommerce.project.user;

import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.*;
import com.ecommerce.project.user.internal.persist.*;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@MySqlSpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "user.session.allowed-origins=https://shop.example")
class UpdateUserApiIntegrationTest {
    @Autowired MockMvc mvc;
    @MockitoSpyBean UserRepository users;
    @Autowired UserSessionRepository sessions;

    @Test @DisplayName("인증된 본인의 이름만 trim하여 변경하고 금지 입력과 타 계정은 보존한다")
    void updateOnlyOwnName() throws Exception {
        // given
        var a = users.saveAndFlush(User.of("사용자A", "a@domain", "$2a$10$" + "a".repeat(53), UserRole.BUYER));
        var b = users.saveAndFlush(User.of("사용자B", "b@domain", "$2a$10$" + "b".repeat(53), UserRole.SELLER));
        var cookie = new Cookie("ECOMMERCE_SESSION", sessions.issue(a.getId(), a.getRole()));
        // when
        mvc.perform(patch("/users/me").cookie(cookie).header("Origin", "https://shop.example")
                .contentType("application/json").content("{\"name\":\" 새이름 \",\"userId\":" + b.getId() + ",\"role\":\"SELLER\",\"email\":\"evil@domain\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.userId").value(a.getId()))
                .andExpect(jsonPath("$.name").value("새이름"))
                .andExpect(jsonPath("$.email").doesNotExist()).andExpect(jsonPath("$.passwordHash").doesNotExist());
        // then
        var saved = users.findById(a.getId()).orElseThrow();
        assertEquals("새이름", saved.getName());
        assertEquals(a.getEmail(), saved.getEmail());
        assertEquals(a.getRole(), saved.getRole());
        assertEquals(a.getPasswordHash(), saved.getPasswordHash());
        assertEquals("사용자B", users.findById(b.getId()).orElseThrow().getName());
    }

    @Test @DisplayName("형식 오류 인증 실패 탈퇴 미존재 및 Origin 위반은 변경하지 않는다")
    void rejectsInvalidRequests() throws Exception {
        // given
        var user = users.saveAndFlush(User.of("원래이름", "invalid@domain", "$2a$10$" + "a".repeat(53), UserRole.BUYER));
        var cookie = new Cookie("ECOMMERCE_SESSION", sessions.issue(user.getId(), user.getRole()));
        // when & then
        for (String body : new String[]{"{}", "{\"name\":null}", "{\"name\":\" \"}", "{\"name\":\"1\"}", "{\"name\":\"1234567\"}"}) {
            mvc.perform(patch("/users/me").cookie(cookie).header("Origin", "https://shop.example").contentType("application/json").content(body))
                    .andExpect(status().isBadRequest());
            assertEquals("원래이름", users.findById(user.getId()).orElseThrow().getName());
        }
        mvc.perform(patch("/users/me").header("Origin", "https://shop.example").contentType("application/json").content("{\"name\":\"새이름\"}"))
                .andExpect(status().isUnauthorized());
        for (String origin : new String[]{"", "https://evil.example"}) {
            var request = patch("/users/me").cookie(cookie).contentType("application/json").content("{\"name\":\"새이름\"}");
            if (!origin.isEmpty()) request.header("Origin", origin);
            mvc.perform(request).andExpect(status().isForbidden());
        }
        user.withdraw();
        users.saveAndFlush(user);
        mvc.perform(patch("/users/me").cookie(cookie).header("Origin", "https://shop.example").contentType("application/json").content("{\"name\":\"새이름\"}"))
                .andExpect(status().isUnauthorized());
        users.deleteById(user.getId());
        mvc.perform(patch("/users/me").cookie(cookie).header("Origin", "https://shop.example").contentType("application/json").content("{\"name\":\"새이름\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test @DisplayName("변경 SQL 실행 후 저장 실패하면 HTTP 500과 실제 DB 롤백을 보장한다")
    void rollbackAfterFlush() throws Exception {
        // given
        var user = users.saveAndFlush(User.of("원래이름", "rollback@domain", "$2a$10$" + "a".repeat(53), UserRole.BUYER));
        var cookie = new Cookie("ECOMMERCE_SESSION", sessions.issue(user.getId(), user.getRole()));
        doAnswer(invocation -> {
            users.flush();
            throw new org.springframework.dao.DataAccessResourceFailureException("저장 실패");
        }).when(users).save(any(User.class));
        // when
        try {
            mvc.perform(patch("/users/me").cookie(cookie).header("Origin", "https://shop.example").contentType("application/json").content("{\"name\":\"새이름\"}"))
                    .andExpect(status().isInternalServerError());
        } finally {
            reset(users);
        }
        // then
        var saved = users.findById(user.getId()).orElseThrow();
        assertEquals("원래이름", saved.getName());
        assertEquals(user.getEmail(), saved.getEmail());
        assertEquals(user.getRole(), saved.getRole());
        assertEquals(user.getPasswordHash(), saved.getPasswordHash());
    }
}
