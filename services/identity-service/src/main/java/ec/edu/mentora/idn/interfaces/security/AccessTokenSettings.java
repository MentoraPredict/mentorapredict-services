package ec.edu.mentora.idn.interfaces.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Which access tokens the service accepts.
 *
 * @param issuer expected {@code iss}. When it is empty, no token is accepted
 * @param jwksUri where to read the public keys; by default, the Keycloak address under the issuer
 * @param audience value that {@code aud} must contain
 */
@ConfigurationProperties("mentora.security.access-token")
record AccessTokenSettings(
    @DefaultValue("") String issuer,
    @DefaultValue("") String jwksUri,
    @DefaultValue("mentora-api") String audience) {

  boolean configured() {
    return !issuer.isBlank();
  }

  String keysAddress() {
    return jwksUri.isBlank() ? issuer + "/protocol/openid-connect/certs" : jwksUri;
  }
}
