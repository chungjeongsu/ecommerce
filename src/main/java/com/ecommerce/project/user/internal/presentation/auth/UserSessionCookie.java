package com.ecommerce.project.user.internal.presentation.auth;
import com.ecommerce.project.user.internal.config.UserSessionProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseCookie;
import lombok.RequiredArgsConstructor;
@RequiredArgsConstructor
public class UserSessionCookie {
 private final UserSessionProperties properties;
 public String extract(HttpServletRequest request) {
  if(request.getCookies()==null) return null;
  String found=null;
  for(var cookie:request.getCookies()) if(cookie.getName().equals(properties.cookieName())) { if(found!=null) return null; found=cookie.getValue(); }
  return found;
 }
 public String issue(String id) { return cookie(id,28800); }
 public String delete() { return cookie("",0); }
 private String cookie(String id,long age) { return ResponseCookie.from(properties.cookieName(),id).path("/").httpOnly(true).secure(true).sameSite("Strict").maxAge(age).build().toString(); }
}
