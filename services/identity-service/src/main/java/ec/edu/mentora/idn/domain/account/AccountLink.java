package ec.edu.mentora.idn.domain.account;

import java.util.Objects;
import java.util.UUID;

/** A Keycloak account linked to an existing person in one institution. */
public record AccountLink(UUID institutionId, UUID personId, UUID keycloakUserId) {
  public AccountLink {
    Objects.requireNonNull(institutionId, "institutionId");
    Objects.requireNonNull(personId, "personId");
    Objects.requireNonNull(keycloakUserId, "keycloakUserId");
  }
}
