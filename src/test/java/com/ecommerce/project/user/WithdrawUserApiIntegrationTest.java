package com.ecommerce.project.user;

import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.domain.*;
import com.ecommerce.project.user.internal.persist.*;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@MySqlSpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties={"user.session.allowed-origins[0]=https://shop.example", "spring.jpa.properties.hibernate.generate_statistics=true"})
class WithdrawUserApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    com.ecommerce.project.user.internal.application.WithdrawUserUseCaseImpl withdrawal;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean(name="userSessionRepository")
    UserSessionRepository sessionStorage;
    @Autowired UserSessionRepository sessions;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired jakarta.persistence.EntityManagerFactory emf;

    @Test
    @DisplayName("가입과 두 장치 로그인 후 탈퇴하면 두 Cookie와 재로그인 및 모든 역할 재가입을 거부한다")
    void withdrawAllDevices() throws Exception {
        // given
        mvc.perform(post("/users").contentType("application/json").content(
                "{\"name\":\"사용자\",\"email\":\"withdraw@domain\",\"password\":\"1234567\",\"role\":\"BUYER\"}"))
                .andExpect(status().isCreated());
        User before = users.findAll().stream().filter(u -> u.getEmail().equals("withdraw@domain")).findFirst().orElseThrow();
        String[] ids = new String[2];
        for (int i = 0; i < 2; i++) {
            String header = mvc.perform(post("/auth/login").header("Origin", "https://shop.example")
                    .contentType("application/json").content(
                    "{\"email\":\"withdraw@domain\",\"password\":\"1234567\",\"role\":\"BUYER\"}"))
                    .andExpect(status().isOk()).andReturn().getResponse().getHeader("Set-Cookie");
            ids[i] = header.split(";", 2)[0].split("=", 2)[1];
        }
        User other = users.saveAndFlush(User.of("판매자", "withdraw@domain", before.getPasswordHash(), UserRole.SELLER));
        String otherSession = sessions.issue(other.getId(), UserRole.SELLER);
        jdbc.update("insert into orders(order_code,buyer_id,order_status,created_at,expires_at) values(UUID_TO_BIN(UUID()),?,'ACCEPTED',NOW(6),DATE_ADD(NOW(6), INTERVAL 1 DAY))", before.getId());
        Long orderId = jdbc.queryForObject("select order_id from orders where buyer_id=?", Long.class, before.getId());
        jdbc.update("insert into payment(order_id,amount,payment_status,pg_order_id,pg_approval_idempotency_key,created_at,expires_at) values(?,100,'DONE','withdraw-order','withdraw-key',NOW(6),DATE_ADD(NOW(6), INTERVAL 1 DAY))", orderId);
        var orderBefore = jdbc.queryForMap("select order_id,HEX(order_code) as code,buyer_id,order_status,created_at,expires_at from orders where order_id=?", orderId);
        var paymentBefore = jdbc.queryForMap("select * from payment where order_id=?", orderId);
        var statistics = emf.unwrap(org.hibernate.SessionFactory.class).getStatistics();
        statistics.clear();
        // when
        String deleted = mvc.perform(delete("/users/me").header("Origin", "https://shop.example")
                .cookie(new Cookie("ECOMMERCE_SESSION", ids[0])))
                .andExpect(status().isNoContent()).andExpect(content().string(""))
                .andReturn().getResponse().getHeader("Set-Cookie");
        // then
        assertEquals(0, statistics.getEntityDeleteCount());
        assertEquals(1, statistics.getEntityUpdateCount());
        assertEquals(orderBefore, jdbc.queryForMap("select order_id,HEX(order_code) as code,buyer_id,order_status,created_at,expires_at from orders where order_id=?", orderId));
        assertEquals(paymentBefore, jdbc.queryForMap("select * from payment where order_id=?", orderId));
        for (String attribute : new String[]{"ECOMMERCE_SESSION=;", "Path=/", "Max-Age=0", "HttpOnly", "Secure", "SameSite=Strict"}) {
            assertTrue(deleted.contains(attribute));
        }
        for (String id : ids) {
            assertTrue(sessions.authenticate(id).isEmpty());
            mvc.perform(get("/users/me").cookie(new Cookie("ECOMMERCE_SESSION", id)))
                    .andExpect(status().isUnauthorized());
        }
        User after = users.findById(before.getId()).orElseThrow();
        assertEquals(UserStatus.WITHDRAWN, after.getStatus());
        assertEquals(before.getPasswordHash(), after.getPasswordHash());
        assertEquals(before.getRole(), after.getRole());
        assertEquals(before.getName(), after.getName());
        assertEquals(UserStatus.ACTIVE, users.findById(other.getId()).orElseThrow().getStatus());
        assertTrue(sessions.authenticate(otherSession).isPresent());
        mvc.perform(post("/auth/login").header("Origin", "https://shop.example").contentType("application/json")
                .content("{\"email\":\"withdraw@domain\",\"password\":\"1234567\",\"role\":\"BUYER\"}"))
                .andExpect(status().isUnauthorized()).andExpect(header().doesNotExist("Set-Cookie"));
        for (String role : new String[]{"BUYER", "SELLER"}) {
            mvc.perform(post("/users").contentType("application/json").content(
                    "{\"name\":\"사용자\",\"email\":\"withdraw@domain\",\"password\":\"1234567\",\"role\":\"" + role + "\"}"))
                    .andExpect(status().isConflict()).andExpect(header().doesNotExist("Set-Cookie"));
        }
    }

    @Test
    @DisplayName("Origin 오류와 인증 실패는 탈퇴하지 않고 Cookie 삭제를 요청하지 않는다")
    void rejectInvalidRequest() throws Exception {
        // given
        User user = users.saveAndFlush(User.of("사용자", "origin-withdraw@domain", "$2a$10$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ01234", UserRole.BUYER));
        String id = sessions.issue(user.getId(), UserRole.BUYER);
        // when & then
        for (String origin : new String[]{"", "https://evil.example"}) {
            mvc.perform(delete("/users/me").header("Origin", origin).cookie(new Cookie("ECOMMERCE_SESSION", id)))
                    .andExpect(status().isForbidden()).andExpect(header().doesNotExist("Set-Cookie"));
        }
        mvc.perform(delete("/users/me").header("Origin", "https://shop.example"))
                .andExpect(status().isUnauthorized()).andExpect(header().doesNotExist("Set-Cookie"));
        assertTrue(sessions.authenticate(id).isPresent());
        assertEquals(UserStatus.ACTIVE, users.findById(user.getId()).orElseThrow().getStatus());
    }
    @Test
    @DisplayName("DB 롤백과 커밋 후 정리 오류 응답 모두 Cookie를 삭제하지 않는다")
    void failuresDoNotDeleteCookie() throws Exception {
        // given
        User user = users.saveAndFlush(User.of("사용자", "failure-http@domain", "$2a$10$" + "a".repeat(53), UserRole.BUYER));
        String id = sessions.issue(user.getId(), user.getRole());
        var command = new com.ecommerce.project.user.internal.application.command.WithdrawUserCommand(user.getId());
        org.mockito.Mockito.doAnswer(invocation -> {
            invocation.callRealMethod();
            users.flush();
            throw new IllegalStateException("rollback");
        }).when(withdrawal).withdraw(command);
        // when & then
        mvc.perform(delete("/users/me").header("Origin", "https://shop.example").cookie(new Cookie("ECOMMERCE_SESSION", id)))
                .andExpect(status().isInternalServerError()).andExpect(header().doesNotExist("Set-Cookie"));
        assertEquals(UserStatus.ACTIVE, users.findById(user.getId()).orElseThrow().getStatus());
        assertTrue(sessions.authenticate(id).isPresent());
        org.mockito.Mockito.doCallRealMethod().when(withdrawal).withdraw(command);
        org.mockito.Mockito.doThrow(new IllegalStateException("cleanup")).when(sessionStorage).deleteAll(user.getId());
        mvc.perform(delete("/users/me").header("Origin", "https://shop.example").cookie(new Cookie("ECOMMERCE_SESSION", id)))
                .andExpect(status().isInternalServerError()).andExpect(header().doesNotExist("Set-Cookie"));
        assertEquals(UserStatus.WITHDRAWN, users.findById(user.getId()).orElseThrow().getStatus());
        assertTrue(sessions.authenticate(id).isEmpty());
        assertThrows(com.ecommerce.project.global.exception.BusinessException.class, () -> sessions.issue(user.getId(), user.getRole()));
    }

}
