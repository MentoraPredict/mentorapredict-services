package ec.edu.mentora.idn.infrastructure.keycloak;

import java.net.URI;
import java.util.Objects;

/**
 * The address of Keycloak as browsers reach it, which its tokens name as issuer. It differs from
 * the one this service calls when both are in a private network.
 */
public record KeycloakPublicAddress(URI url) {
  public KeycloakPublicAddress {
    Objects.requireNonNull(url, "url");
  }

  String realmAddress(String realm) {
    return url.toString().replaceAll("/+$", "") + "/realms/" + realm;
  }
}
