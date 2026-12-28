package com.ecommerce.project.user;
import com.ecommerce.project.support.MySqlSpringBootTest;
import com.ecommerce.project.user.internal.application.usecase.ResolveUserSessionUseCase;
import com.ecommerce.project.user.internal.persist.*;
import com.ecommerce.project.user.internal.domain.*;
import com.ecommerce.project.user.internal.presentation.auth.*;
import jakarta.servlet.http.Cookie;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@MySqlSpringBootTest @AutoConfigureMockMvc
@Import(UserSessionAuthenticationIntegrationTest.Probe.class)
@org.springframework.test.context.TestPropertySource(properties={"user.session.allowed-origins[0]=https://shop.example", "spring.jpa.properties.hibernate.generate_statistics=true"})
class UserSessionAuthenticationIntegrationTest {
 @RestController static class Probe {
  @GetMapping("/users/me/probe") AuthenticatedUser probe(@CurrentUser AuthenticatedUser user) { return user; }
  @PostMapping("/auth/logout") String logoutProbe() {return "logout-public";}
  @GetMapping("/products/session-probe") String publicProbe() {return "public";}
 }
 @Autowired MockMvc mvc;
 @MockitoSpyBean UserSessionRepository sessions;
 @MockitoSpyBean Probe probe;
 @Autowired UserRepository users;
 @Autowired org.springframework.security.crypto.password.PasswordEncoder encoder;
 @Autowired EntityManagerFactory emf;
 @MockitoSpyBean ResolveUserSessionUseCase resolve;
 @BeforeEach void resetSpy(){clearInvocations(resolve);}
 @SuppressWarnings("unchecked")
 @Test @DisplayName("만료와 차단 세션은 실제 필터에서 한 번 검증한 뒤 401로 종료하고 Controller에 진입하지 않는다")
 void expiredAndBlockedSessions() throws Exception {
  // given
  String expired=sessions.issue(601,UserRole.BUYER);
  String blocked=sessions.issue(602,UserRole.SELLER);
  var records=(java.util.Map<String,UserSessionRecord>)org.springframework.test.util.ReflectionTestUtils.getField(sessions,"sessions");
  var groups=(java.util.Set<Long>)org.springframework.test.util.ReflectionTestUtils.getField(sessions,"blocked");
  var old=java.time.Instant.now().minus(java.time.Duration.ofHours(9));
  records.put(expired,new UserSessionRecord(601,UserRole.BUYER,old,old));
  groups.add(602L);
  try {
   for(String id:java.util.List.of(expired,blocked)) {
    clearInvocations(resolve,probe);
    // when & then
    mvc.perform(get("/users/me/probe").cookie(new Cookie("ECOMMERCE_SESSION",id)))
      .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value("인증에 실패했습니다."));
    verify(resolve,times(1)).execute(new com.ecommerce.project.user.internal.application.command.ResolveUserSessionCommand(id));
    verifyNoInteractions(probe);
   }
  } finally {groups.remove(602L);}
 }
 @Test @DisplayName("회원가입과 테스트 전용 로그아웃 공개 경로는 잘못된 Cookie가 있어도 인증을 우회한다")
 void registrationAndLogoutBypassAuthentication() throws Exception {
  // given
  clearInvocations(probe);
  // when & then
  mvc.perform(post("/users").header("Origin","https://shop.example")
    .cookie(new Cookie("ECOMMERCE_SESSION","invalid")).contentType("application/json")
    .content("{\"name\":\"사용자\",\"email\":\"public@domain\",\"password\":\"1234567\",\"role\":\"BUYER\"}"))
    .andExpect(status().isCreated()).andExpect(jsonPath("$.email").value("public@domain"));
  mvc.perform(post("/auth/logout").header("Origin","https://shop.example")
    .cookie(new Cookie("ECOMMERCE_SESSION","invalid")))
    .andExpect(status().isOk()).andExpect(content().string("logout-public"));
  verify(probe,times(1)).logoutProbe();
  verifyNoInteractions(resolve);
 }
 @Test @DisplayName("실제 필터와 Resolver는 요청당 메모리 인증 한 번과 SQL 0회로 사용자를 격리한다")
 void filterAndResolver() throws Exception {
  // given
  String first=sessions.issue(501,UserRole.BUYER), second=sessions.issue(502,UserRole.SELLER);
  var stats=emf.unwrap(SessionFactory.class).getStatistics(); stats.clear();
  // when & then
  mvc.perform(get("/users/me/probe").cookie(new Cookie("ECOMMERCE_SESSION",first)))
    .andExpect(status().isOk()).andExpect(jsonPath("$.userId").value(501));
  verify(resolve,times(1)).execute(any());
  mvc.perform(get("/users/me/probe").cookie(new Cookie("ECOMMERCE_SESSION",second)))
    .andExpect(status().isOk()).andExpect(jsonPath("$.userId").value(502));
  verify(resolve,times(2)).execute(any()); assertEquals(0,stats.getPrepareStatementCount());
  mvc.perform(get("/users/me/probe")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value("인증에 실패했습니다."));
  mvc.perform(get("/products/session-probe")).andExpect(status().isOk());
  verify(resolve,times(3)).execute(any());
 }
 @Test @DisplayName("로그인 성공은 안전한 Cookie만 발급하며 만료 Cookie도 공개 로그인에 영향을 주지 않는다")
 void login() throws Exception {
  // given
  users.saveAndFlush(User.of("사용자","Login@domain",encoder.encode("1234567"),UserRole.BUYER));
  doAnswer(invocation -> {
   assertFalse(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
   return invocation.callRealMethod();
  }).when(sessions).issue(anyLong(),any());
  // when & then
  mvc.perform(post("/auth/login").secure(true).header("Origin","https://shop.example")
    .cookie(new Cookie("ECOMMERCE_SESSION","expired")).contentType("application/json")
    .content("{\"email\":\"Login@domain\",\"role\":\"BUYER\",\"password\":\"1234567\"}"))
    .andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"))
    .andExpect(header().string("Set-Cookie",org.hamcrest.Matchers.allOf(org.hamcrest.Matchers.containsString("HttpOnly"),org.hamcrest.Matchers.containsString("Secure"),org.hamcrest.Matchers.containsString("SameSite=Strict"),org.hamcrest.Matchers.containsString("Path=/"))))
    .andExpect(jsonPath("$.sessionId").doesNotExist()).andExpect(jsonPath("$.passwordHash").doesNotExist());
  verifyNoInteractions(resolve);
 }
 @Test @DisplayName("계정 미존재와 비밀번호 불일치 및 탈퇴는 동일한 401이며 Cookie를 발급하지 않는다")
 void failures() throws Exception {
  // given
  users.saveAndFlush(User.of("사용자","wrong@domain",encoder.encode("7654321"),UserRole.BUYER));
  var withdrawn=User.of("탈퇴자","gone@domain",encoder.encode("1234567"),UserRole.BUYER); withdrawn.withdraw(); users.saveAndFlush(withdrawn);
  // when & then
  for(String email:java.util.List.of("missing@domain","wrong@domain","gone@domain"))
   mvc.perform(post("/auth/login").header("Origin","https://shop.example").contentType("application/json")
    .content("{\"email\":\""+email+"\",\"role\":\"BUYER\",\"password\":\"1234567\"}"))
    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value("인증에 실패했습니다."))
    .andExpect(header().doesNotExist("Set-Cookie"));
 }
 @Test @DisplayName("허용되지 않은 Origin과 Origin 없는 로그인 및 CORS를 거부하고 입력 오류는 400이다")
 void originAndValidation() throws Exception {
  // given & when & then
  mvc.perform(post("/auth/login").contentType("application/json").content("{}" )).andExpect(status().isForbidden());
  mvc.perform(post("/auth/login").header("Origin","https://evil.example").contentType("application/json").content("{}" )).andExpect(status().isForbidden());
  mvc.perform(options("/auth/login").header("Origin","https://evil.example").header("Access-Control-Request-Method","POST")).andExpect(status().isForbidden());
  mvc.perform(post("/auth/login").header("Origin","https://shop.example").contentType("application/json").content("{}" )).andExpect(status().isBadRequest());
 }
}
