package ec.edu.mentora.aud.interfaces.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Which access tokens the service accepts: those of Keycloak and those that identity-service signs
 * itself, whatever method the user signed in with.
 *
 * @param issuer expected {@code iss} of Keycloak. When it is empty, no Keycloak token is accepted
 * @param jwksUri where to read the public keys; by default, the Keycloak address under the issuer
 * @param audience value that {@code aud} must contain
 * @param identityIssuer expected {@code iss} of identity-service. When it is empty, no token of
 *     identity-service is accepted
 * @param identityJwksUri where identity-service publishes its public keys ({@code /oauth2/jwks});
 *     by default, that path under the issuer
 */
@ConfigurationProperties("mentora.security.access-token")
record AccessTokenSettings(
    @DefaultValue("") String issuer,
    @DefaultValue("") String jwksUri,
    @DefaultValue("mentora-api") String audience,
    @DefaultValue("") String identityIssuer,
    @DefaultValue("") String identityJwksUri) {

  boolean configured() {
    return !issuer.isBlank();
  }

  boolean identityConfigured() {
    return !identityIssuer.isBlank();
  }

  String identityKeysAddress() {
    return identityJwksUri.isBlank() ? identityIssuer + "/oauth2/jwks" : identityJwksUri;
  }

  String keysAddress() {
    return jwksUri.isBlank() ? issuer + "/protocol/openid-connect/certs" : jwksUri;
  }
}
