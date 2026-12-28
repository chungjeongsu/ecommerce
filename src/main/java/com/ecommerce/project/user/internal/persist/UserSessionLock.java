package com.ecommerce.project.user.internal.persist;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
public final class UserSessionLock {
 private final ReentrantLock[] locks = java.util.stream.IntStream.range(0,256).mapToObj(i -> new ReentrantLock()).toArray(ReentrantLock[]::new);
 public <T> T withLock(long userId, Supplier<T> work) {
  var lock = locks[Math.floorMod(Long.hashCode(userId), locks.length)];
  lock.lock(); try { return work.get(); } finally { lock.unlock(); }
 }
}
