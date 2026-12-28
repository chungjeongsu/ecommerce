package com.ecommerce.project.user.internal.presentation.auth;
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
  assertThrows(com.ecommerce.project.global.exception.BusinessException.class,()->resolver.resolveArgument(parameter,null,web,null));
  request.setAttribute(AuthenticatedUser.ATTRIBUTE,"wrong");
  assertThrows(com.ecommerce.project.global.exception.BusinessException.class,()->resolver.resolveArgument(parameter,null,web,null));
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
}
