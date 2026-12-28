package com.ecommerce.project.user.internal.application;
import com.ecommerce.project.user.internal.application.command.LogoutUserCommand;
import com.ecommerce.project.user.internal.persist.*;
import com.ecommerce.project.user.internal.domain.UserRole;
import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class LogoutUserUseCaseImplTest {
 @Test @DisplayName("빈 Cookie는 저장소에 전달하지 않고 Cookie 삭제를 요청한다")
 void emptyCookie() {
  // given
  var sessions=mock(UserSessionRepository.class); var logout=new LogoutUserUseCaseImpl(sessions);
  // when & then
  for(String id:new String[]{null,""," "}) assertTrue(logout.execute(new LogoutUserCommand(id)).deleteCookie());
  verifyNoInteractions(sessions);
 }
 @Test @DisplayName("반복 로그아웃과 재시작 이후에도 성공하며 다른 장치는 유지한다")
 void logoutAndRestart() {
  // given
  var sessions=new InMemoryUserSessionRepositoryImpl(new UserSessionLock(),Clock.systemUTC(),()->UUID.randomUUID().toString());
  var logout=new LogoutUserUseCaseImpl(sessions);
  String id=sessions.issue(1,UserRole.BUYER), other=sessions.issue(1,UserRole.BUYER);
  // when & then
  assertTrue(logout.execute(new LogoutUserCommand(id)).deleteCookie());
  assertTrue(logout.execute(new LogoutUserCommand(id)).deleteCookie());
  assertTrue(sessions.authenticate(id).isEmpty()); assertTrue(sessions.authenticate(other).isPresent());
  var restarted=new LogoutUserUseCaseImpl(new InMemoryUserSessionRepositoryImpl(new UserSessionLock(),Clock.systemUTC(),()->"new"));
  assertTrue(restarted.execute(new LogoutUserCommand(id)).deleteCookie());
 }
}
