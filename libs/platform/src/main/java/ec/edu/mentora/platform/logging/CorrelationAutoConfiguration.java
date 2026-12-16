package ec.edu.mentora.platform.logging;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * Registers the correlation filters only in a servlet service that sets {@code
 * mentora.logging.correlation.enabled}. Every other service that depends on this library gets
 * nothing.
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass(
    name = {
      "jakarta.servlet.Filter",
      "org.springframework.web.filter.OncePerRequestFilter",
      "org.slf4j.MDC"
    })
@ConditionalOnProperty(name = "mentora.logging.correlation.enabled", havingValue = "true")
public final class CorrelationAutoConfiguration {

  /** After the filter of Spring Security, whose default order is -100. */
  private static final int AFTER_SECURITY = 0;

  @Bean
  FilterRegistrationBean<CorrelationFilter> correlationFilter() {
    FilterRegistrationBean<CorrelationFilter> registration =
        new FilterRegistrationBean<>(new CorrelationFilter());
    registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
    return registration;
  }

  /** Only for a resource server: the other services have no token to read. */
  @Configuration(proxyBeanMethods = false)
  @ConditionalOnClass(
      name = {
        "org.springframework.security.core.context.SecurityContextHolder",
        "org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken"
      })
  static class CallerConfiguration {

    @Bean
    FilterRegistrationBean<CorrelationFilter.Caller> correlationCallerFilter() {
      FilterRegistrationBean<CorrelationFilter.Caller> registration =
          new FilterRegistrationBean<>(new CorrelationFilter.Caller());
      registration.setOrder(AFTER_SECURITY);
      return registration;
    }
  }
}
