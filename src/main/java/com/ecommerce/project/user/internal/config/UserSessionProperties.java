package com.ecommerce.project.user.internal.config;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
@ConfigurationProperties("user.session")
public record UserSessionProperties(String cookieName, List<String> allowedOrigins) {
 public UserSessionProperties {
  if(cookieName==null) cookieName="ECOMMERCE_SESSION";
  allowedOrigins=allowedOrigins==null?List.of():List.copyOf(allowedOrigins);
 }
}
