package ec.edu.mentora.idn.infrastructure.keycloak;

import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/** What an ID token of Keycloak must prove: its signature, issuer, audience and expiry. */
@Configuration(proxyBeanMethods = false)
class KeycloakIdTokenConfiguration {
  @Bean
  KeycloakIdTokens keycloakIdTokens(KeycloakSettings settings, KeycloakPublicAddress address) {
    NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withJwkSetUri(
                settings.baseUrl()
                    + "/realms/"
                    + settings.realm()
                    + "/protocol/openid-connect/certs")
            .build();
    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefaultWithIssuer(address.realmAddress(settings.realm())),
            new JwtClaimValidator<List<String>>(
                "aud", audiences -> audiences != null && audiences.contains(settings.clientId()))));
    return new KeycloakIdTokens(decoder);
  }
}
