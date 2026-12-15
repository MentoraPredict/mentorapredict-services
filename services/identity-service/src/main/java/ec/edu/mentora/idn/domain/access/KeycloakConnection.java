package ec.edu.mentora.idn.domain.access;

import ec.edu.mentora.idn.domain.history.HistoryRecord.FieldChange;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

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

  /**
   * What differs from a previous connection, to be written in the history.
   *
   * @param newSecret whether a secret was written again; its value is never recorded
   */
  public List<FieldChange> changesFrom(@Nullable KeycloakConnection previous, boolean newSecret) {
    List<FieldChange> changes =
        new ArrayList<>(
            Stream.of(
                    new FieldChange(
                        "baseUrl",
                        previous == null ? null : previous.baseUrl.toString(),
                        baseUrl.toString()),
                    new FieldChange(
                        "publicUrl",
                        previous == null ? null : previous.publicUrl.toString(),
                        publicUrl.toString()),
                    new FieldChange("realm", previous == null ? null : previous.realm, realm),
                    new FieldChange(
                        "clientId", previous == null ? null : previous.clientId, clientId))
                .filter(FieldChange::differs)
                .toList());
    if (newSecret) {
      changes.add(FieldChange.hidden("secret"));
    }
    return changes;
  }

  private static URI withoutTrailingSlash(URI address) {
    return URI.create(withoutTrailingSlashes(address.toString()));
  }

  public static String withoutTrailingSlashes(String address) {
    int end = address.length();
    while (end > 0 && address.charAt(end - 1) == '/') {
      end--;
    }
    return address.substring(0, end);
  }

  /** A connection together with the secret of its client, which is never printed. */
  public record KeycloakCredentials(KeycloakConnection connection, String secret) {
    @Override
    public String toString() {
      return "KeycloakCredentials[redacted]";
    }
  }

  /** Why a Keycloak configuration cannot be used. */
  public enum KeycloakProblem {
    /** The address is malformed, not https, or points inside this server. */
    ADDRESS_NOT_ALLOWED,
    /** There is no stored secret that may be sent to that address. */
    SECRET_REQUIRED,
    UNREACHABLE,
    REALM_NOT_FOUND,
    /** The realm names another public address as its issuer. */
    PUBLIC_ADDRESS_MISMATCH,
    /** The client identifier or its secret are not accepted. */
    CLIENT_REJECTED,
    /** The service account cannot manage the users of the realm. */
    MISSING_PERMISSIONS,
    /** The client does not allow signing in and coming back to this service. */
    CALLBACK_NOT_ALLOWED
  }
}
