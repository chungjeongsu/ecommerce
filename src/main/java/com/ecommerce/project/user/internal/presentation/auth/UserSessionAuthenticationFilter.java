package com.ecommerce.project.user.internal.presentation.auth;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.application.command.ResolveUserSessionCommand;
import com.ecommerce.project.user.internal.application.usecase.ResolveUserSessionUseCase;
public class UserSessionAuthenticationFilter extends OncePerRequestFilter {
 private final ResolveUserSessionUseCase resolve;
 private final UserSessionCookie cookies;
 private final HandlerExceptionResolver errors;
 public UserSessionAuthenticationFilter(ResolveUserSessionUseCase resolve,UserSessionCookie cookies,HandlerExceptionResolver errors) { this.resolve=resolve; this.cookies=cookies; this.errors=errors; }
 @Override protected boolean shouldNotFilter(HttpServletRequest request) {
  String path=request.getRequestURI().substring(request.getContextPath().length());
  return !(path.equals("/users/me") || path.startsWith("/users/me/")) || request.getMethod().equals("OPTIONS");
 }
 @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException,IOException {
  try {
   var user=resolve.execute(new ResolveUserSessionCommand(cookies.extract(request)));
   request.setAttribute(AuthenticatedUser.ATTRIBUTE,new AuthenticatedUser(user.userId(),user.role()));
  } catch(BusinessException exception) { errors.resolveException(request,response,null,exception); return; }
  chain.doFilter(request,response);
 }
}
