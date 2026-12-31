package com.ecommerce.project.user.internal.persist;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import com.ecommerce.project.user.internal.domain.UserRole;
class InMemoryUserSessionRepositoryImplTest {
 static class Time extends Clock {
  volatile Instant now=Instant.parse("2026-01-01T00:00:00Z");
  public java.time.ZoneId getZone(){return ZoneOffset.UTC;}
  public Clock withZone(java.time.ZoneId z){return this;}
  public Instant instant(){return now;}
 }
 @Test @DisplayName("미사용 30분 직전에는 갱신하고 정각과 이후에는 만료한다")
 void idleBoundaries() {
  // given
  for(long seconds:new long[]{1799,1800,1801}) {
   Time time=new Time(); var store=new InMemoryUserSessionRepositoryImpl(new UserSessionLock(),time,()->UUID.randomUUID().toString());
   String id=store.issue(1,UserRole.BUYER); Instant issued=time.now;
   // when
   time.now=issued.plusSeconds(seconds); var result=store.authenticate(id);
   // then
   assertEquals(seconds<1800,result.isPresent());
   result.ifPresent(r->{assertEquals(issued,r.issuedAt()); assertEquals(time.now,r.lastAccessAt());});
  }
 }
 @Test @DisplayName("반복 요청으로 갱신해도 8시간 정각과 이후에는 절대 만료한다")
 void absoluteBoundaries() {
  // given
  for(long seconds:new long[]{28799,28800,28801}) {
   Time time=new Time(); var store=new InMemoryUserSessionRepositoryImpl(new UserSessionLock(),time,()->UUID.randomUUID().toString());
   String id=store.issue(1,UserRole.BUYER); Instant issued=time.now;
   // when
   for(int minute=20;minute<=460;minute+=20) {time.now=issued.plusSeconds(minute*60); assertEquals(issued,store.authenticate(id).orElseThrow().issuedAt());}
   time.now=issued.plusSeconds(seconds);
   // then
   assertEquals(seconds<28800,store.authenticate(id).isPresent());
  }
 }
 @Test @DisplayName("충돌한 ID를 덮어쓰지 않고 재발급하며 새 저장소에는 세션이 없다")
 void collisionAndRestart() {
  // given
  Time time=new Time(); AtomicInteger sequence=new AtomicInteger();
  var store=new InMemoryUserSessionRepositoryImpl(new UserSessionLock(),time,()->sequence.getAndIncrement()<2?"collision":"new");
  // when
  String first=store.issue(1,UserRole.BUYER); String second=store.issue(2,UserRole.SELLER);
  // then
  assertNotEquals(first,second); assertEquals(1,store.authenticate(first).orElseThrow().userId());
  assertEquals(2,store.authenticate(second).orElseThrow().userId());
  assertTrue(new InMemoryUserSessionRepositoryImpl(new UserSessionLock(),time,()->"x").authenticate(first).isEmpty());
 }
 @SuppressWarnings("unchecked")
 @Test @DisplayName("장벽으로 경합하는 발급과 정리 이후 두 인덱스는 일치하고 다른 사용자는 유지한다")
 void cleanupRace() throws Exception {
  // given
  Time time=new Time(); var store=new InMemoryUserSessionRepositoryImpl(new UserSessionLock(),time,()->UUID.randomUUID().toString());
  String expired=store.issue(1,UserRole.BUYER); time.now=time.now.plusSeconds(1800); String other=store.issue(2,UserRole.SELLER);
  var barrier=new CyclicBarrier(3);
  try(var pool=Executors.newFixedThreadPool(2)) {
   var issue=pool.submit(()->{barrier.await(5,TimeUnit.SECONDS);return store.issue(1,UserRole.BUYER);});
   var clean=pool.submit(()->{barrier.await(5,TimeUnit.SECONDS);return store.authenticate(expired);});
   // when
   barrier.await(5,TimeUnit.SECONDS); String fresh=issue.get(5,TimeUnit.SECONDS); assertTrue(clean.get(5,TimeUnit.SECONDS).isEmpty());
   // then
   assertTrue(store.authenticate(fresh).isPresent()); assertTrue(store.authenticate(other).isPresent());
   var a=store.getClass().getDeclaredField("sessions"); a.setAccessible(true);
   var b=store.getClass().getDeclaredField("byUser"); b.setAccessible(true);
   var sessions=(Map<String,UserSessionRecord>)a.get(store); var users=(Map<Long,Set<String>>)b.get(store);
   assertEquals(Set.of(fresh),users.get(1L)); assertEquals(Set.of(other),users.get(2L));
   assertEquals(sessions.keySet(),users.values().stream().flatMap(Set::stream).collect(java.util.stream.Collectors.toSet()));
  }
 }
 @SuppressWarnings("unchecked")
 @Test @DisplayName("차단된 사용자 그룹은 인증 갱신과 신규 발급을 거부한다")
 void blockedGroup() throws Exception {
  // given
  Time time=new Time(); var store=new InMemoryUserSessionRepositoryImpl(new UserSessionLock(),time,()->"id"); String id=store.issue(1,UserRole.BUYER);
  var field=store.getClass().getDeclaredField("blocked"); field.setAccessible(true); ((Set<Long>)field.get(store)).add(1L);
  // when & then
  assertTrue(store.authenticate(id).isEmpty());
  assertThrows(com.ecommerce.project.global.exception.BusinessException.class,()->store.issue(1,UserRole.BUYER));
 }
 @Test @DisplayName("공통 잠금은 재진입 가능하며 동일 사용자 작업을 직렬화한다")
 void reentrantLock() {
  // given
  var locks=new UserSessionLock();
  // when & then
  assertEquals(42,locks.withLock(1,()->locks.withLock(1,()->42)));
 }
 @Test @DisplayName("사용자 잠금을 잡은 동안 다른 사용자는 진행하며 같은 사용자는 해제 후 진행한다")
 void userIsolation() throws Exception {
  // given
  var locks=new UserSessionLock(); var entered=new CountDownLatch(1); var release=new CountDownLatch(1);
  try(var pool=Executors.newFixedThreadPool(2)) {
   var held=pool.submit(()->locks.withLock(1,()->{entered.countDown();try {assertTrue(release.await(5,TimeUnit.SECONDS));} catch(InterruptedException e){throw new IllegalStateException(e);}return true;}));
   assertTrue(entered.await(5,TimeUnit.SECONDS));
   // when & then
   try { assertEquals(2,pool.submit(()->locks.withLock(2,()->2)).get(5,TimeUnit.SECONDS)); }
   finally {release.countDown();}
   assertTrue(held.get(5,TimeUnit.SECONDS));
  }
 }
 @SuppressWarnings("unchecked")
 @Test @DisplayName("같은 사용자 잠금에서 삭제와 경합하는 인증은 삭제된 세션을 재생성하지 않는다")
 void deletionRace() throws Exception {
  // given
  var locks=new UserSessionLock(); var store=new InMemoryUserSessionRepositoryImpl(locks,new Time(),()->"id"); String id=store.issue(1,UserRole.BUYER);
  var a=store.getClass().getDeclaredField("sessions");a.setAccessible(true);
  var b=store.getClass().getDeclaredField("byUser");b.setAccessible(true);
  var stripes=(java.util.concurrent.locks.ReentrantLock[])org.springframework.test.util.ReflectionTestUtils.getField(locks,"locks");
  var stripe=stripes[1];
  var worker=new AtomicReference<Thread>();
  try(var pool=Executors.newSingleThreadExecutor()) {
   var pending=locks.withLock(1,()->{
    var future=pool.submit(()->{worker.set(Thread.currentThread());return store.authenticate(id);});
    long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
    while(worker.get()==null || !stripe.hasQueuedThread(worker.get())) {
     assertTrue(System.nanoTime()<deadline,"최초 소유자 조회 후 사용자 잠금 대기에 도달해야 한다");
     Thread.onSpinWait();
    }
    // when: 최초 조회 후 잠금 대기 중인 인증보다 삭제를 먼저 완료한다.
    store.delete(id);
    return future;
   });
   // then
   assertTrue(pending.get(5,TimeUnit.SECONDS).isEmpty()); assertTrue(store.authenticate(id).isEmpty());
   assertTrue(((Map<?,?>)a.get(store)).isEmpty()); assertTrue(((Map<?,?>)b.get(store)).isEmpty());
  }
 }

 @Test @DisplayName("현재 세션만 삭제하고 반복 삭제와 누락 및 만료 삭제는 멱등이며 빈 목록을 정리한다")
 void deleteCurrent() {
  // given
  Time time=new Time(); var store=new InMemoryUserSessionRepositoryImpl(new UserSessionLock(),time,()->UUID.randomUUID().toString());
  String first=store.issue(1,UserRole.BUYER), device=store.issue(1,UserRole.BUYER), other=store.issue(2,UserRole.SELLER);
  // when
  store.delete(first); store.delete(first); store.delete(null); store.delete(""); store.delete("missing");
  // then
  assertTrue(store.authenticate(first).isEmpty());
  assertTrue(store.authenticate(device).isPresent()); assertTrue(store.authenticate(other).isPresent());
  store.delete(device);
  var users=(Map<?,?>)org.springframework.test.util.ReflectionTestUtils.getField(store,"byUser");
  assertFalse(users.containsKey(1L));
  time.now=time.now.plusSeconds(1800); store.delete(other);
  assertTrue(users.isEmpty());
  assertTrue(((Map<?,?>)org.springframework.test.util.ReflectionTestUtils.getField(store,"sessions")).isEmpty());
 }
 @Test @DisplayName("최초 조회 후 잠금 대기한 단건 삭제와 전체 삭제는 세션을 재생성하지 않고 두 인덱스를 정리한다")
 void deleteAllRace() throws Exception {
  // given
  var locks=new UserSessionLock(); var store=new InMemoryUserSessionRepositoryImpl(locks,new Time(),()->UUID.randomUUID().toString());
  String id=store.issue(1,UserRole.BUYER); store.issue(1,UserRole.BUYER); String other=store.issue(2,UserRole.SELLER);
  var stripes=(java.util.concurrent.locks.ReentrantLock[])org.springframework.test.util.ReflectionTestUtils.getField(locks,"locks");
  var worker=new AtomicReference<Thread>();
  try(var pool=Executors.newSingleThreadExecutor()) {
   var pending=locks.withLock(1,()->{
    var future=pool.submit(()->{worker.set(Thread.currentThread());store.delete(id);});
    long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
    while(worker.get()==null || !stripes[1].hasQueuedThread(worker.get())) {
     assertTrue(System.nanoTime()<deadline,"단건 삭제가 최초 조회 후 잠금에서 대기해야 한다"); Thread.onSpinWait();
    }
    // when
    store.deleteAll(1);
    return future;
   });
   pending.get(5,TimeUnit.SECONDS);
   // then
   assertTrue(store.authenticate(id).isEmpty()); assertTrue(store.authenticate(other).isPresent());
   assertEquals(Set.of(other),((Map<?,?>)org.springframework.test.util.ReflectionTestUtils.getField(store,"sessions")).keySet());
   assertEquals(Map.of(2L,Set.of(other)),org.springframework.test.util.ReflectionTestUtils.getField(store,"byUser"));
  }
 }

 @Test @DisplayName("차단 복구는 기존 차단 상태와 두 장치 세션을 보존한다")
 void restorePreviousBlock() {
  // given
  var store=new InMemoryUserSessionRepositoryImpl(new UserSessionLock(),new Time(),()->UUID.randomUUID().toString());
  String first=store.issue(1,UserRole.BUYER), second=store.issue(1,UserRole.BUYER);
  // when
  boolean previous=store.block(1);
  // then
  assertFalse(previous); assertTrue(store.authenticate(first).isEmpty());
  assertThrows(com.ecommerce.project.global.exception.BusinessException.class,()->store.issue(1,UserRole.BUYER));
  store.restoreBlock(1,previous);
  assertTrue(store.authenticate(first).isPresent()); assertTrue(store.authenticate(second).isPresent());
  assertFalse(store.block(1)); assertTrue(store.block(1));
  store.restoreBlock(1,true);
  assertTrue(store.authenticate(first).isEmpty());
 }

 @Test @DisplayName("전체 삭제는 모든 장치와 인덱스 및 차단 메타데이터를 정리하고 다른 사용자를 보존한다")
 void deleteAllDevices() {
  // given
  var store=new InMemoryUserSessionRepositoryImpl(new UserSessionLock(),new Time(),()->UUID.randomUUID().toString());
  String first=store.issue(1,UserRole.BUYER), second=store.issue(1,UserRole.BUYER), other=store.issue(2,UserRole.SELLER);
  store.block(1);
  // when
  store.deleteAll(1); store.deleteAll(1);
  // then
  assertTrue(store.authenticate(first).isEmpty()); assertTrue(store.authenticate(second).isEmpty());
  assertTrue(store.authenticate(other).isPresent());
  assertEquals(Set.of(other),((Map<?,?>)org.springframework.test.util.ReflectionTestUtils.getField(store,"sessions")).keySet());
  assertEquals(Map.of(2L,Set.of(other)),org.springframework.test.util.ReflectionTestUtils.getField(store,"byUser"));
  assertTrue(((Set<?>)org.springframework.test.util.ReflectionTestUtils.getField(store,"blocked")).isEmpty());
 }

 @SuppressWarnings("unchecked")
 @Test @DisplayName("일부 세션 정리가 실패해도 차단과 목록을 유지하며 반복 정리로 복구한다")
 void cleanupFailureRetry() {
  // given
  var store=new InMemoryUserSessionRepositoryImpl(new UserSessionLock(),new Time(),()->UUID.randomUUID().toString());
  String first=store.issue(1,UserRole.BUYER), second=store.issue(1,UserRole.BUYER), other=store.issue(2,UserRole.SELLER);
  var original=(Map<String,UserSessionRecord>)org.springframework.test.util.ReflectionTestUtils.getField(store,"sessions");
  var fails=new AtomicBoolean(true);
  var failing=new ConcurrentHashMap<String,UserSessionRecord>(original) {
   @Override public UserSessionRecord remove(Object key) {
    if(fails.getAndSet(false)) throw new IllegalStateException("정리 실패");
    return super.remove(key);
   }
  };
  org.springframework.test.util.ReflectionTestUtils.setField(store,"sessions",failing);
  store.block(1);
  // when & then
  assertThrows(IllegalStateException.class,()->store.deleteAll(1));
  assertTrue(store.authenticate(first).isEmpty()); assertTrue(store.authenticate(second).isEmpty());
  assertThrows(com.ecommerce.project.global.exception.BusinessException.class,()->store.issue(1,UserRole.BUYER));
  assertTrue(((Map<?,?>)org.springframework.test.util.ReflectionTestUtils.getField(store,"byUser")).containsKey(1L));
  store.deleteAll(1); store.deleteAll(1);
  assertTrue(store.authenticate(first).isEmpty()); assertTrue(store.authenticate(second).isEmpty());
  assertTrue(store.authenticate(other).isPresent());
  assertEquals(Map.of(2L,Set.of(other)),org.springframework.test.util.ReflectionTestUtils.getField(store,"byUser"));
  assertTrue(((Set<?>)org.springframework.test.util.ReflectionTestUtils.getField(store,"blocked")).isEmpty());
 }

 @Test @DisplayName("갱신과 로그아웃이 실제 공통 잠금에서 대기하는 동안 전체 삭제해도 세션이 부활하지 않는다")
 void revokeWhileRefreshAndLogoutWait() throws Exception {
  // given
  var locks=new UserSessionLock(); var store=new InMemoryUserSessionRepositoryImpl(locks,new Time(),()->UUID.randomUUID().toString());
  String first=store.issue(1,UserRole.BUYER), second=store.issue(1,UserRole.BUYER), other=store.issue(2,UserRole.SELLER);
  var stripes=(java.util.concurrent.locks.ReentrantLock[])org.springframework.test.util.ReflectionTestUtils.getField(locks,"locks");
  var refreshThread=new AtomicReference<Thread>(); var logoutThread=new AtomicReference<Thread>();
  try(var pool=Executors.newFixedThreadPool(2)) {
   var work=locks.withLock(1,()->{
    var refresh=pool.submit(()->{refreshThread.set(Thread.currentThread());return store.authenticate(first);});
    var logout=pool.submit(()->{logoutThread.set(Thread.currentThread());store.delete(second);});
    long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
    while(refreshThread.get()==null || logoutThread.get()==null || !stripes[1].hasQueuedThread(refreshThread.get()) || !stripes[1].hasQueuedThread(logoutThread.get())) {
     assertTrue(System.nanoTime()<deadline,"갱신과 로그아웃 모두 최초 조회를 마치고 공통 잠금에서 대기해야 한다"); Thread.onSpinWait();
    }
    // when
    store.block(1); store.deleteAll(1);
    return List.of(refresh,logout);
   });
   // then
   assertTrue(((Optional<?>)work.get(0).get(5,TimeUnit.SECONDS)).isEmpty()); work.get(1).get(5,TimeUnit.SECONDS);
   assertTrue(store.authenticate(first).isEmpty()); assertTrue(store.authenticate(second).isEmpty()); assertTrue(store.authenticate(other).isPresent());
   assertEquals(Map.of(2L,Set.of(other)),org.springframework.test.util.ReflectionTestUtils.getField(store,"byUser"));
   assertEquals(Set.of(other),((Map<?,?>)org.springframework.test.util.ReflectionTestUtils.getField(store,"sessions")).keySet());
  }
 }

    @Test
    @DisplayName("잠금 안의 작업이 실패해도 예외를 전달하고 다른 스레드의 같은 사용자 작업을 허용한다")
    void releasesLockAfterFailure() throws Exception {
        // given
        UserSessionLock locks = new UserSessionLock();
        IllegalStateException failure = new IllegalStateException("작업 실패");

        // when
        IllegalStateException actual = assertThrows(IllegalStateException.class,
                () -> locks.withLock(1L, () -> {
                    throw failure;
                }));

        // then
        assertSame(failure, actual);
        FutureTask<Integer> nextWork = new FutureTask<>(() -> locks.withLock(1L, () -> 42));
        Thread.startVirtualThread(nextWork);
        assertEquals(42, nextWork.get(5, TimeUnit.SECONDS));
    }
}
