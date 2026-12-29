package com.ecommerce.project.user.internal.persist;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import com.ecommerce.project.user.internal.domain.UserRole;
public final class InMemoryUserSessionRepositoryImpl implements UserSessionRepository {
 private final Map<String,UserSessionRecord> sessions = new ConcurrentHashMap<>();
 private final Map<Long,Set<String>> byUser = new ConcurrentHashMap<>();
 private final Set<Long> blocked = ConcurrentHashMap.newKeySet();
 private final UserSessionLock locks;
 private final Clock clock;
 private final Supplier<String> ids;
 public InMemoryUserSessionRepositoryImpl(UserSessionLock locks, Clock clock, Supplier<String> ids) {
  this.locks=locks; this.clock=clock; this.ids=ids;
 }
 @Override public String issue(long userId, UserRole role) {
  return locks.withLock(userId, () -> {
   if(blocked.contains(userId)) throw new com.ecommerce.project.global.exception.BusinessException(com.ecommerce.project.user.internal.exception.UserErrorCode.UNAUTHENTICATED);
   Instant now=clock.instant(); clean(userId,now);
   var record=new UserSessionRecord(userId,role,now,now);
   String id; do { id=ids.get(); } while(sessions.putIfAbsent(id,record)!=null);
   byUser.computeIfAbsent(userId,k -> new HashSet<>()).add(id);
   return id;
  });
 }
 @Override public Optional<UserSessionRecord> authenticate(String id) {
  if(id==null || id.isBlank()) return Optional.empty();
  var owner=sessions.get(id); if(owner==null) return Optional.empty();
  return locks.withLock(owner.userId(), () -> {
   var record=sessions.get(id); Instant now=clock.instant();
   clean(owner.userId(),now);
   if(record==null || record.userId()!=owner.userId() || blocked.contains(owner.userId()) || expired(record,now)) return Optional.empty();
   var refreshed=new UserSessionRecord(record.userId(),record.role(),record.issuedAt(),now);
   sessions.put(id,refreshed); return Optional.of(refreshed);
  });
 }
 @Override public void delete(String id) {
  if(id==null || id.isBlank()) return;
  var owner=sessions.get(id);
  if(owner==null) return;
  locks.withLock(owner.userId(), () -> {
   var current=sessions.get(id);
   if(current!=null && current.userId()==owner.userId()) {
    sessions.remove(id);
    var list=byUser.get(owner.userId());
    if(list!=null) {
     list.remove(id);
     if(list.isEmpty()) byUser.remove(owner.userId());
    }
   }
   return null;
  });
 }
 @Override public void deleteAll(long userId) {
  locks.withLock(userId, () -> {
   var list=byUser.get(userId);
   if(list!=null) list.forEach(sessions::remove);
   byUser.remove(userId);
   blocked.remove(userId);
   return null;
  });
 }
 @Override public boolean block(long userId) {
  return locks.withLock(userId, () -> !blocked.add(userId));
 }
 @Override public void restoreBlock(long userId, boolean previouslyBlocked) {
  locks.withLock(userId, () -> {
   if(previouslyBlocked) blocked.add(userId);
   else blocked.remove(userId);
   return null;
  });
 }
 private boolean expired(UserSessionRecord r,Instant now) {
  return !now.isBefore(r.lastAccessAt().plus(Duration.ofMinutes(30))) || !now.isBefore(r.issuedAt().plus(Duration.ofHours(8)));
 }
 private void clean(long userId, Instant now) {
  var list=byUser.get(userId); if(list==null) return;
  list.removeIf(id -> { var r=sessions.get(id); if(r==null) return true; if(expired(r,now)) { sessions.remove(id,r); return true; } return false; });
  if(list.isEmpty()) byUser.remove(userId);
 }
}
