package ec.edu.mentora.idn.domain.role;

import ec.edu.mentora.idn.domain.role.BaseRolePermissions.Scope;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A permission given to one user, or denied to them, on top of their roles. A grant names its
 * scopes; a denial without scopes covers every scope the matrix has for the permission.
 */
public record DirectPermission(Effect effect, String permission, Set<Scope> scopes) {

  /** Whether the permission is added to those of the roles or taken out of them. */
  public enum Effect {
    GRANT,
    DENY
  }

  public DirectPermission {
    Set<Scope> named = EnumSet.noneOf(Scope.class);
    named.addAll(scopes);
    scopes = Collections.unmodifiableSet(named);
  }

  /** What it covers today: the scopes it names, or all of the matrix when it names none. */
  public Set<Scope> reach() {
    Set<Scope> reach = EnumSet.noneOf(Scope.class);
    reach.addAll(BaseRolePermissions.ceiling(permission));
    if (!scopes.isEmpty()) {
      reach.retainAll(scopes);
    }
    return Collections.unmodifiableSet(reach);
  }

  /** The letters of the scopes it names, always in the same order; empty when it names none. */
  public String letters() {
    return scopes.stream().map(scope -> String.valueOf(scope.code())).collect(Collectors.joining());
  }
}
