package com.ecommerce.project.user.internal.config;
import com.ecommerce.project.user.internal.presentation.auth.*;
import com.ecommerce.project.user.internal.application.usecase.ResolveUserSessionUseCase;
import java.util.List;
import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.config.annotation.*;
@Configuration
@org.springframework.boot.context.properties.EnableConfigurationProperties(UserSessionProperties.class)
public class UserWebConfig implements WebMvcConfigurer {
 private final UserSessionProperties properties;
 public UserWebConfig(UserSessionProperties properties) { this.properties=properties; }
 @Bean UserSessionCookie userSessionCookie(UserSessionProperties properties) { return new UserSessionCookie(properties); }
 @Bean FilterRegistrationBean<UserSessionAuthenticationFilter> userAuthentication(@Lazy ResolveUserSessionUseCase resolve,UserSessionCookie cookies,@Lazy @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) {
  var registration=new FilterRegistrationBean<>(new UserSessionAuthenticationFilter(resolve,cookies,errors));
  registration.addUrlPatterns("/*"); registration.setOrder(10); return registration;
 }
 @Override public void addArgumentResolvers(List<org.springframework.web.method.support.HandlerMethodArgumentResolver> resolvers) { resolvers.add(new CurrentUserArgumentResolver()); }
 @Override public void addCorsMappings(CorsRegistry registry) {
  for(String path:List.of("/users/**","/auth/**")) registry.addMapping(path).allowedOrigins(properties.allowedOrigins().toArray(String[]::new)).allowedMethods("GET","POST","PUT","PATCH","DELETE","OPTIONS").allowCredentials(true);
 }
 @Override public void addInterceptors(InterceptorRegistry registry) {
  registry.addInterceptor(new org.springframework.web.servlet.HandlerInterceptor() {
   @Override public boolean preHandle(jakarta.servlet.http.HttpServletRequest request,jakarta.servlet.http.HttpServletResponse response,Object handler) throws Exception {
    if(!List.of("GET","HEAD","OPTIONS").contains(request.getMethod()) && (request.getHeader("Origin")==null || !properties.allowedOrigins().contains(request.getHeader("Origin")))) {
     response.setStatus(403); response.setContentType("application/json"); response.getWriter().write("{\"message\":\"허용되지 않은 Origin입니다.\"}"); return false;
    }
    return true;
   }
  }).addPathPatterns("/users/me","/users/me/**","/auth/**");
 }
}
