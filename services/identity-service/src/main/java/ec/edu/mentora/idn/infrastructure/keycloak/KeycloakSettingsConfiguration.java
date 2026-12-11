package ec.edu.mentora.idn.infrastructure.keycloak;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class KeycloakSettingsConfiguration {
  @Bean
  KeycloakSettings keycloakSettings(
      @Value("${mentora.keycloak.base-url}") URI url,
      @Value("${mentora.keycloak.realm}") String realm,
      @Value("${mentora.keycloak.client-id}") String clientId,
      @Value("${mentora.keycloak.client-secret}") String clientSecret) {
    return new KeycloakSettings(url, realm, clientId, clientSecret);
  }

  @Bean
  KeycloakPublicAddress keycloakPublicAddress(
      KeycloakSettings settings, @Value("${mentora.keycloak.public-url:}") String url) {
    return new KeycloakPublicAddress(url.isBlank() ? settings.baseUrl() : URI.create(url));
  }
}
