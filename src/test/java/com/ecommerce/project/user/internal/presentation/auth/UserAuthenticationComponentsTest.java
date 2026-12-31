package com.ecommerce.project.user.internal.presentation.auth;
import com.ecommerce.project.user.internal.application.usecase.ResolveUserSessionUseCase;
import com.ecommerce.project.user.internal.application.command.ResolveUserSessionCommand;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.exception.UserErrorCode;
import org.springframework.web.servlet.HandlerExceptionResolver;
import jakarta.servlet.FilterChain;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import com.ecommerce.project.user.internal.application.result.ResolveUserSessionResult;
import static org.mockito.Mockito.doAnswer;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import com.ecommerce.project.user.internal.config.UserSessionProperties;
import com.ecommerce.project.user.internal.domain.UserRole;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.core.MethodParameter;
import jakarta.servlet.http.Cookie;
class UserAuthenticationComponentsTest {
 void endpoint(@CurrentUser AuthenticatedUser user, AuthenticatedUser unannotated, @CurrentUser String wrong) {}
 @Test @DisplayName("Resolver는 지정된 타입과 어노테이션만 지원하고 서버 속성만 반환한다")
 void resolverContract() throws Exception {
  // given
  var resolver=new CurrentUserArgumentResolver();
  var method=getClass().getDeclaredMethod("endpoint",AuthenticatedUser.class,AuthenticatedUser.class,String.class);
  var parameter=new MethodParameter(method,0);
  var request=new MockHttpServletRequest(); var web=new ServletWebRequest(request);
  // when & then
  assertTrue(resolver.supportsParameter(parameter));
  assertFalse(resolver.supportsParameter(new MethodParameter(method,1)));
  assertFalse(resolver.supportsParameter(new MethodParameter(method,2)));
  request.addParameter("userId","999");
  assertThrows(BusinessException.class,()->resolver.resolveArgument(parameter,null,web,null));
  request.setAttribute(AuthenticatedUser.ATTRIBUTE,"wrong");
  assertThrows(BusinessException.class,()->resolver.resolveArgument(parameter,null,web,null));
  var user=new AuthenticatedUser(1,UserRole.BUYER); request.setAttribute(AuthenticatedUser.ATTRIBUTE,user);
  assertSame(user,resolver.resolveArgument(parameter,null,web,null));
 }
 @Test @DisplayName("Cookie 추출과 삭제는 같은 이름과 보안 속성을 사용한다")
 void cookieContract() {
  // given
  var cookies=new UserSessionCookie(new UserSessionProperties(null,java.util.List.of())); var request=new MockHttpServletRequest();
  // when & then
  assertNull(cookies.extract(request)); request.setCookies(new Cookie("other","x"),new Cookie("ECOMMERCE_SESSION","id"));
  assertEquals("id",cookies.extract(request));
  for(String header:java.util.List.of(cookies.issue("id"),cookies.delete())) {
   assertTrue(header.contains("Secure")); assertTrue(header.contains("HttpOnly")); assertTrue(header.contains("SameSite=Strict")); assertTrue(header.contains("Path=/"));
  }
  assertTrue(cookies.issue("id").contains("Max-Age=28800")); assertTrue(cookies.delete().contains("Max-Age=0"));
 }

 @Test
 @DisplayName("동일한 세션 쿠키가 중복되면 인증에 사용할 값을 반환하지 않는다")
 void duplicateSessionCookies() {
  // given
  var cookies = new UserSessionCookie(new UserSessionProperties(null, java.util.List.of()));
  var request = new MockHttpServletRequest();
  request.setCookies(new Cookie("ECOMMERCE_SESSION", ""), new Cookie("ECOMMERCE_SESSION", "second"));
  // when
  var sessionId = cookies.extract(request);
  // then
  assertNull(sessionId);
 }

 @Test
 @DisplayName("인증은 컨텍스트 경로를 제외한 내 계정 경로에 적용하고 OPTIONS는 제외한다")
 void authenticationPaths() {
  // given
  var filter = new UserSessionAuthenticationFilter(null, null, null);
  var request = new MockHttpServletRequest();
  request.setContextPath("/shop");
  request.setMethod("GET");
  // when & then
  for (String path : java.util.List.of("/users/me", "/users/me/password")) {
   request.setRequestURI("/shop" + path);
   assertFalse(filter.shouldNotFilter(request));
  }
  for (String path : java.util.List.of("/users", "/users/member", "/auth/login", "/auth/logout")) {
   request.setRequestURI("/shop" + path);
   assertTrue(filter.shouldNotFilter(request));
  }
  request.setRequestURI("/shop/users/me");
  request.setMethod("OPTIONS");
  assertTrue(filter.shouldNotFilter(request));
 }

 @Test
 @DisplayName("인증 실패는 예외 처리기에 위임하고 다음 필터를 실행하지 않는다")
 void authenticationFailureStopsChain() throws Exception {
  // given
  var resolve = mock(ResolveUserSessionUseCase.class);
  var errors = mock(HandlerExceptionResolver.class);
  var chain = mock(FilterChain.class);
  var cookies = new UserSessionCookie(new UserSessionProperties(null, java.util.List.of()));
  var request = new MockHttpServletRequest();
  var response = new MockHttpServletResponse();
  var exception = new BusinessException(
    UserErrorCode.UNAUTHENTICATED);
  when(resolve.execute(new ResolveUserSessionCommand(null)))
    .thenThrow(exception);
  var filter = new UserSessionAuthenticationFilter(resolve, cookies, errors);
  // when
  filter.doFilterInternal(request, response, chain);
  // then
  verify(errors).resolveException(request, response, null, exception);
  verifyNoInteractions(chain);
  assertNull(request.getAttribute(AuthenticatedUser.ATTRIBUTE));
 }

 @Test
 @DisplayName("인증된 사용자를 요청에 전달한 뒤 다음 필터를 실행한다")
 void authenticationPassesUserToChain() throws Exception {
  // given
  var resolve = mock(ResolveUserSessionUseCase.class);
  var errors = mock(HandlerExceptionResolver.class);
  var cookies = new UserSessionCookie(new UserSessionProperties(null, java.util.List.of()));
  var request = new MockHttpServletRequest();
  request.setCookies(new Cookie("ECOMMERCE_SESSION", "session"));
  var response = new MockHttpServletResponse();
  when(resolve.execute(new ResolveUserSessionCommand("session")))
    .thenReturn(new ResolveUserSessionResult(7, UserRole.SELLER));
  var filter = new UserSessionAuthenticationFilter(resolve, cookies, errors);
  var chain = mock(FilterChain.class);
  doAnswer(invocation -> {
   assertEquals(new AuthenticatedUser(7, UserRole.SELLER), request.getAttribute(AuthenticatedUser.ATTRIBUTE));
   return null;
  }).when(chain).doFilter(request, response);
  // when
  filter.doFilterInternal(request, response, chain);
  // then
  verify(chain).doFilter(request, response);
  verifyNoInteractions(errors);
 }
}
