package ec.edu.mentora.idn.domain.role;

import java.util.Set;
import java.util.UUID;

/**
 * A role defined by an institution. It is identified by a stable UUID, so renaming it does not
 * change what the tokens carry: {@code CUSTOM:<uuid>}. Its permissions all belong to the catalogue.
 */
public record CustomRole(UUID id, String name, Set<String> permissions) {
  public static final int MAX_NAME_LENGTH = 80;
  private static final String TOKEN_PREFIX = "CUSTOM:";

  public CustomRole {
    name = name.strip();
    if (name.isEmpty()
        || name.length() > MAX_NAME_LENGTH
        || name.chars().anyMatch(Character::isISOControl)) {
      throw new IllegalArgumentException("Invalid role name");
    }
    if (permissions.isEmpty() || !PermissionCatalogue.unknown(permissions).isEmpty()) {
      throw new IllegalArgumentException("A role needs permissions of the catalogue");
    }
    permissions = Set.copyOf(permissions);
  }

  /** The value of this role in the {@code roles} claim of a token. */
  public String tokenValue() {
    return TOKEN_PREFIX + id;
  }
}
