package ec.edu.mentora.tenant.interfaces.security;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Which access tokens the service accepts: those of Keycloak and, optionally, those that
 * identity-service signs. Without any issuer the service starts and rejects every token.
 *
 * @param issuer expected {@code iss} of Keycloak
 * @param jwksUri where to read the keys of Keycloak; by default, under the issuer
 * @param audience value that {@code aud} must contain
 * @param identityIssuer expected {@code iss} of identity-service, empty to not accept its tokens
 * @param identityJwksUri where identity-service publishes its keys, usually {@code /oauth2/jwks}
 */
@ConfigurationProperties("mentora.security.access-token")
record TokenSettings(
    @DefaultValue("") String issuer,
    @DefaultValue("") String jwksUri,
    @DefaultValue("mentora-api") String audience,
    @DefaultValue("") String identityIssuer,
    @DefaultValue("") String identityJwksUri) {

  /** Issuer and address of the keys of each trusted issuer, in order. */
  Map<String, String> trustedKeys() {
    Map<String, String> trusted = new LinkedHashMap<>();
    if (!issuer.isBlank()) {
      trusted.put(issuer, jwksUri.isBlank() ? issuer + "/protocol/openid-connect/certs" : jwksUri);
    }
    if (!identityIssuer.isBlank() && !identityJwksUri.isBlank()) {
      trusted.put(identityIssuer, identityJwksUri);
    }
    return trusted;
  }
}
