package com.ecommerce.project.user;

import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.persist.*;
import com.ecommerce.project.user.internal.domain.*;
import com.ecommerce.project.user.internal.presentation.auth.UserSessionCookie;
import jakarta.persistence.EntityManagerFactory;
import jakarta.servlet.http.Cookie;
import org.hibernate.SessionFactory;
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
@TestPropertySource(properties={"user.session.allowed-origins[0]=https://shop.example","spring.jpa.properties.hibernate.generate_statistics=true"})
class LogoutUserApiIntegrationTest {
 @Autowired MockMvc mvc;
 @Autowired UserSessionRepository sessions;
 @Autowired UserRepository users;
 @Autowired org.springframework.security.crypto.password.PasswordEncoder encoder;
 @Autowired UserSessionCookie cookies;
 @Autowired EntityManagerFactory emf;

 @Test @DisplayName("두 장치 로그인 후 현재 Cookie만 삭제하고 다른 장치와 타 사용자를 유지하며 SQL을 실행하지 않는다")
 void logoutCurrentDevice() throws Exception {
  // given
  users.saveAndFlush(User.of("사용자","logout@domain",encoder.encode("1234567"),UserRole.BUYER));
  String[] ids=new String[2];
  for(int i=0;i<2;i++) {
   var response=mvc.perform(post("/auth/login").header("Origin","https://shop.example").contentType("application/json")
     .content("{\"email\":\"logout@domain\",\"role\":\"BUYER\",\"password\":\"1234567\"}"))
     .andExpect(status().isOk()).andReturn().getResponse();
   ids[i]=response.getHeader("Set-Cookie").split(";",2)[0].split("=",2)[1];
  }
  String other=sessions.issue(999,UserRole.SELLER);
  var stats=emf.unwrap(SessionFactory.class).getStatistics(); stats.clear();
  // when & then
  for(int i=0;i<2;i++) mvc.perform(post("/auth/logout").header("Origin","https://shop.example")
    .cookie(new Cookie("ECOMMERCE_SESSION",ids[0])))
    .andExpect(status().isNoContent()).andExpect(content().string(""))
    .andExpect(header().string("Set-Cookie",org.hamcrest.Matchers.allOf(
      org.hamcrest.Matchers.containsString("ECOMMERCE_SESSION=;"), org.hamcrest.Matchers.containsString("Path=/"),
      org.hamcrest.Matchers.containsString("Max-Age=0"), org.hamcrest.Matchers.containsString("HttpOnly"),
      org.hamcrest.Matchers.containsString("Secure"), org.hamcrest.Matchers.containsString("SameSite=Strict"))));
  assertTrue(sessions.authenticate(ids[0]).isEmpty());
  assertTrue(sessions.authenticate(ids[1]).isPresent()); assertTrue(sessions.authenticate(other).isPresent());
  assertEquals(0,stats.getPrepareStatementCount());
 }

 @SuppressWarnings("unchecked")
 @Test @DisplayName("누락과 빈 Cookie 및 만료와 재시작으로 사라진 Cookie도 멱등 204와 동일 속성 삭제 Cookie를 반환한다")
 void absentAndExpired() throws Exception {
  // given
  String expired=sessions.issue(701,UserRole.BUYER);
  var records=(java.util.Map<String,UserSessionRecord>)org.springframework.test.util.ReflectionTestUtils.getField(sessions,"sessions");
  var old=java.time.Instant.now().minusSeconds(28801);
  records.put(expired,new UserSessionRecord(701,UserRole.BUYER,old,old));
  // when & then
  for(String id:new String[]{null,"",expired,"lost-after-restart"}) {
   var request=post("/auth/logout").header("Origin","https://shop.example");
   if(id!=null) request.cookie(new Cookie("ECOMMERCE_SESSION",id));
   mvc.perform(request).andExpect(status().isNoContent()).andExpect(header().string("Set-Cookie",org.hamcrest.Matchers.allOf(
      org.hamcrest.Matchers.containsString("ECOMMERCE_SESSION=;"), org.hamcrest.Matchers.containsString("Path=/"),
      org.hamcrest.Matchers.containsString("Max-Age=0"), org.hamcrest.Matchers.containsString("HttpOnly"),
      org.hamcrest.Matchers.containsString("Secure"), org.hamcrest.Matchers.containsString("SameSite=Strict"))));
  }
  assertTrue(sessions.authenticate(expired).isEmpty());
  String issued=cookies.issue("example"), deleted=cookies.delete();
  for(String attribute:new String[]{"Path=/","HttpOnly","Secure","SameSite=Strict"}) {
   assertTrue(issued.contains(attribute)); assertTrue(deleted.contains(attribute));
  }
  assertTrue(deleted.contains("Max-Age=0"));
 }

 @Test @DisplayName("Origin 누락과 비허용 Origin은 로그아웃을 거부하고 현재 세션을 보존한다")
 void originProtection() throws Exception {
  // given
  String id=sessions.issue(702,UserRole.BUYER);
  // when & then
  mvc.perform(post("/auth/logout").cookie(new Cookie("ECOMMERCE_SESSION",id))).andExpect(status().isForbidden());
  mvc.perform(post("/auth/logout").header("Origin","https://evil.example").cookie(new Cookie("ECOMMERCE_SESSION",id))).andExpect(status().isForbidden());
  assertTrue(sessions.authenticate(id).isPresent());
 }
}
