package ec.edu.mentora.idn.domain.access;

import java.net.URI;

/**
 * Where the Keycloak of an institution is and which client of it this service is.
 *
 * @param baseUrl the address this service calls
 * @param publicUrl the address browsers use, which its tokens name as issuer
 */
public record KeycloakConnection(URI baseUrl, URI publicUrl, String realm, String clientId) {
  public KeycloakConnection {
    baseUrl = withoutTrailingSlash(baseUrl);
    publicUrl = withoutTrailingSlash(publicUrl);
  }

  /** What the tokens of this realm say issued them. */
  public String issuer() {
    return publicUrl + "/realms/" + realm;
  }

  private static URI withoutTrailingSlash(URI address) {
    return URI.create(address.toString().replaceAll("/+$", ""));
  }
}
