package ec.edu.mentora.idn.interfaces.security;

import ec.edu.mentora.platform.correlation.CorrelationContext;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * The origins of the web application, which may call this service from the browser and send its
 * session cookie. Without any, the service answers no cross-origin request: the local web reaches
 * it through its own proxy.
 */
@Component
class WebOrigins {
  private final List<String> origins;

  WebOrigins(@Value("${mentora.web.allowed-origins:}") List<String> origins) {
    this.origins = origins.stream().filter(origin -> !origin.isBlank()).toList();
  }

  UrlBasedCorsConfigurationSource source() {
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    if (!origins.isEmpty()) {
      CorsConfiguration web = new CorsConfiguration();
      // Spring refuses "*" together with credentials, so every origin has to be named.
      web.setAllowedOrigins(origins);
      web.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
      web.setAllowedHeaders(
          List.of("Authorization", "Content-Type", "X-Mentora-CSRF", CorrelationContext.HEADER));
      // So the application can quote it when it reports a failure.
      web.setExposedHeaders(List.of(CorrelationContext.HEADER));
      web.setAllowCredentials(true);
      web.setMaxAge(600L);
      source.registerCorsConfiguration("/**", web);
    }
    return source;
  }
}
