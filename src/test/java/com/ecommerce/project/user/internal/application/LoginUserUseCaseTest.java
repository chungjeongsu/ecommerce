package com.ecommerce.project.user.internal.application;
import com.ecommerce.project.user.internal.persist.*;
import com.ecommerce.project.user.internal.application.command.*;
import com.ecommerce.project.user.internal.application.result.*;
import com.ecommerce.project.user.internal.domain.*;
import com.ecommerce.project.global.exception.BusinessException;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class LoginUserUseCaseTest {
 @Test @DisplayName("로그인은 같은 사용자 잠금 해제 후 재조회하며 세션 발급이 끝날 때까지 잠금을 유지한다")
 void lockCoversAuthenticationAndIssue() throws Exception {
  // given
  var locks=new UserSessionLock();
  var stripe=((java.util.concurrent.locks.ReentrantLock[])org.springframework.test.util.ReflectionTestUtils.getField(locks,"locks"))[1];
  var authentication=mock(LoginUserUseCaseImpl.class);
  var sessions=mock(UserSessionRepository.class);
  var command=new LoginUserCommand("a@b",UserRole.BUYER,"1234567");
  var facade=new LoginUserUseCaseFacade(authentication,locks,sessions);
  var worker=new java.util.concurrent.atomic.AtomicReference<Thread>();
  var competitor=new java.util.concurrent.atomic.AtomicReference<Thread>();
  when(authentication.findCandidate(command)).thenReturn(1L);
  when(authentication.authenticate(1,command)).thenAnswer(invocation -> {
   assertTrue(stripe.isHeldByCurrentThread(),"별도 인증 재조회는 사용자 잠금 안에서 실행해야 한다");
   return new LoginUserAuthenticationResult(1,"사용자","a@b",UserRole.BUYER,UserStatus.ACTIVE);
  });
  try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
   var competing=new java.util.concurrent.atomic.AtomicReference<java.util.concurrent.Future<Boolean>>();
   when(sessions.issue(1,UserRole.BUYER)).thenAnswer(invocation -> {
    assertTrue(stripe.isHeldByCurrentThread(),"발급 단계까지 Facade 잠금을 유지해야 한다");
    competing.set(pool.submit(()->{competitor.set(Thread.currentThread());return locks.withLock(1,()->true);}));
    long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
    while(competitor.get()==null || !stripe.hasQueuedThread(competitor.get())) {
     assertTrue(System.nanoTime()<deadline,"발급 중 같은 사용자 작업은 잠금을 기다려야 한다");
     Thread.onSpinWait();
    }
    assertFalse(competing.get().isDone());
    return "new";
   });
   java.util.concurrent.Future<LoginUserResult> login;
   stripe.lock();
   try {
    // when
    login=pool.submit(()->{worker.set(Thread.currentThread());return facade.execute(command);});
    long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
    while(worker.get()==null || !stripe.hasQueuedThread(worker.get())) {
     assertTrue(System.nanoTime()<deadline,"로그인은 같은 사용자 잠금을 기다려야 한다");
     Thread.onSpinWait();
    }
    // then
    verify(authentication,never()).authenticate(anyLong(),any());
    verifyNoInteractions(sessions);
   } finally {stripe.unlock();}
   assertEquals("new",login.get(5,java.util.concurrent.TimeUnit.SECONDS).sessionId());
   assertTrue(competing.get().get(5,java.util.concurrent.TimeUnit.SECONDS));
  }
 }
 @Test @DisplayName("계정 인증 실패는 세션을 발급하지 않고 잠금 안에서 계정을 다시 확인한다")
 void failureHasNoSession() {
  // given
  var authentication=mock(LoginUserUseCaseImpl.class); var sessions=mock(UserSessionRepository.class); var locks=new UserSessionLock();
  var facade=new LoginUserUseCaseFacade(authentication,locks,sessions); var command=new LoginUserCommand("a@b",UserRole.BUYER,"1234567");
  when(authentication.findCandidate(command)).thenReturn(1L);
  when(authentication.authenticate(1,command)).thenThrow(new BusinessException(com.ecommerce.project.user.internal.exception.UserErrorCode.UNAUTHENTICATED));
  // when & then
  assertThrows(BusinessException.class,()->facade.execute(command)); verifyNoInteractions(sessions);
  var order=inOrder(authentication); order.verify(authentication).findCandidate(command); order.verify(authentication).authenticate(1,command);
 }
 @Test @DisplayName("로그인은 재조회 인증 결과의 역할로 새로운 장치 세션을 발급한다")
 void issueAfterAuthentication() {
  // given
  var authentication=mock(LoginUserUseCaseImpl.class); var sessions=mock(UserSessionRepository.class);
  var facade=new LoginUserUseCaseFacade(authentication,new UserSessionLock(),sessions); var command=new LoginUserCommand("a@b",UserRole.SELLER,"1234567");
  when(authentication.findCandidate(command)).thenReturn(1L);
  when(authentication.authenticate(1,command)).thenReturn(new LoginUserAuthenticationResult(1,"판매자","a@b",UserRole.SELLER,UserStatus.ACTIVE));
  when(sessions.issue(1,UserRole.SELLER)).thenReturn("new");
  // when
  var result=facade.execute(command);
  // then
  assertEquals("new",result.sessionId());
  assertEquals(1L,result.userId());
  assertEquals("판매자",result.name());
  assertEquals("a@b",result.email());
  assertEquals(UserRole.SELLER,result.role());
  assertEquals(UserStatus.ACTIVE,result.status());
  var order=inOrder(authentication,sessions);
  order.verify(authentication).findCandidate(command); order.verify(authentication).authenticate(1,command); order.verify(sessions).issue(1,UserRole.SELLER);
  assertFalse(command.toString().contains("1234567")); assertFalse(result.toString().contains("new"));
 }
 @Test @DisplayName("인증은 BCrypt 대조 및 ACTIVE 상태를 확인하고 잘못된 비밀번호와 탈퇴를 거부한다")
 void credentials() {
  // given
  var users=mock(UserRepository.class); var encoder=new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(4);
  var impl=new LoginUserUseCaseImpl(users,encoder); var user=User.of("사용자","a@b",encoder.encode("1234567"),UserRole.BUYER);
  org.springframework.test.util.ReflectionTestUtils.setField(user,"id",1L); when(users.findById(1L)).thenReturn(java.util.Optional.of(user));
  // when & then
  assertEquals(1,impl.authenticate(1,new LoginUserCommand("a@b",UserRole.BUYER,"1234567")).userId());
  assertThrows(BusinessException.class,()->impl.authenticate(1,new LoginUserCommand("a@b",UserRole.BUYER,"7654321")));
  user.withdraw(); assertThrows(BusinessException.class,()->impl.authenticate(1,new LoginUserCommand("a@b",UserRole.BUYER,"1234567")));
 }
 @Test @DisplayName("메모리 인증 결과에는 사용자와 역할만 포함하며 누락 세션을 재생성하지 않는다")
 void resolve() {
  // given
  var store=new InMemoryUserSessionRepositoryImpl(new UserSessionLock(),java.time.Clock.systemUTC(),()->"id"); var resolve=new ResolveUserSessionUseCaseImpl(store);
  // when & then
  assertThrows(BusinessException.class,()->resolve.execute(new ResolveUserSessionCommand(null)));
  assertThrows(BusinessException.class,()->resolve.execute(new ResolveUserSessionCommand("absent")));
  store.issue(1,UserRole.BUYER); assertEquals(new ResolveUserSessionResult(1,UserRole.BUYER),resolve.execute(new ResolveUserSessionCommand("id")));
 }
}
