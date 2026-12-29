package com.ecommerce.project.user.internal.presentation.auth;
import org.springframework.core.MethodParameter;
import org.springframework.web.method.support.*;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.bind.support.WebDataBinderFactory;
public class CurrentUserArgumentResolver implements HandlerMethodArgumentResolver {
 public boolean supportsParameter(MethodParameter p) { return p.hasParameterAnnotation(CurrentUser.class) && p.getParameterType()==AuthenticatedUser.class; }
 public Object resolveArgument(MethodParameter p, ModelAndViewContainer c, NativeWebRequest r, WebDataBinderFactory b) {
  Object value=r.getAttribute(AuthenticatedUser.ATTRIBUTE,0);
  if(value instanceof AuthenticatedUser) return value;
  throw new com.ecommerce.project.global.exception.BusinessException(com.ecommerce.project.user.internal.exception.UserErrorCode.UNAUTHENTICATED);
 }
}
