package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.infrastructure.keycloak.KeycloakAuthorizations.KeycloakIdTokens;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

/**
 * What an ID token of Keycloak must prove: its signature, issuer, audience and expiry. One reader
 * is kept for each connection, so the signing keys are not downloaded at every sign-in.
 */
@Component
final class KeycloakIdTokenCache {
  private final Map<Expected, KeycloakIdTokens> readers = new ConcurrentHashMap<>();

  KeycloakIdTokens of(KeycloakConnections.Resolved keycloak) {
    String realm = keycloak.settings().realm();
    return readers.computeIfAbsent(
        new Expected(
            keycloak.settings().baseUrl() + "/realms/" + realm + "/protocol/openid-connect/certs",
            keycloak.address().realmAddress(realm),
            keycloak.settings().clientId()),
        KeycloakIdTokenCache::reader);
  }

  private static KeycloakIdTokens reader(Expected expected) {
    NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(expected.keys()).build();
    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefaultWithIssuer(expected.issuer()),
            new JwtClaimValidator<List<String>>(
                "aud", audiences -> audiences != null && audiences.contains(expected.audience()))));
    return new KeycloakIdTokens(decoder);
  }

  private record Expected(String keys, String issuer, String audience) {}
}
