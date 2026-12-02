package ec.edu.mentora.idn.infrastructure.keycloak;

import ec.edu.mentora.idn.application.port.out.account.AccountLookupPort;
import java.util.List;
import java.util.UUID;

/**
 * Confirms in Keycloak that an account belongs to an institution.
 *
 * <p>Provisional rule: an account has exactly one institution, in its {@code tid} attribute, which
 * only administrators can edit. Choosing between several institutions is not designed yet.
 */
public final class KeycloakAccountLookup implements AccountLookupPort {
  private static final String INSTITUTION_ATTRIBUTE = "tid";

  private final KeycloakUserClient users;

  /** Creates the adapter for the realm of the settings. */
  public KeycloakAccountLookup(KeycloakSettings settings) {
    this.users = new KeycloakUserClient(settings);
  }

  @Override
  public boolean existsInInstitution(UUID institutionId, UUID accountId) {
    List<String> expected = List.of(institutionId.toString());
    return users
        .find(accountId)
        .map(user -> user.attribute(INSTITUTION_ATTRIBUTE).equals(expected))
        .orElse(false);
  }
}
