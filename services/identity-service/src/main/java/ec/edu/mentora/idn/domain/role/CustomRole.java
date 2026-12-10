package ec.edu.mentora.idn.domain.role;

import java.util.Set;
import java.util.UUID;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;
import ec.edu.mentora.idn.domain.role.CustomRole.BaseRole;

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

  /**
   * The institution roles every institution has, as published in {@code
   * libs/contracts/identity/roles-v1.md}; a test keeps both identical. Platform roles are not among
   * them, so an institution can never assign one.
   */
  public enum BaseRole {
    ADM,
    AUT,
    SEC,
    INS,
    DOC,
    EST,
    REP,
    DEC,
    FIN,
    CTE;

    /** Tells whether the code is a base role or one of those custom roles of the institution. */
    public static boolean isAssignable(String code, Collection<CustomRole> customRoles) {
      return Arrays.stream(values()).anyMatch(role -> role.name().equals(code))
          || customRoles.stream().anyMatch(role -> role.tokenValue().equals(code));
    }
  }

  /**
   * The permissions a custom role may combine. The same list is published in {@code
   * libs/contracts/identity/permissions-v1.md}; a test keeps both identical.
   */
  public static final class PermissionCatalogue {
    private static final Set<String> CODES =
        Set.of(
            "idn.account.create",
            "idn.role.read",
            "idn.role.manage",
            "idn.access-method.read",
            "idn.access-method.manage",
            "idn.session.revoke",
            "tnt.institution.read",
            "tnt.institution.manage",
            "peo.person.read",
            "peo.person.manage",
            "grd.grade.read",
            "grd.grade.record",
            "att.attendance.read",
            "att.attendance.record",
            "aud.log.read");

    private PermissionCatalogue() {}

    /** Every code, in alphabetical order. */
    public static List<String> all() {
      return List.copyOf(new TreeSet<>(CODES));
    }

    public static boolean contains(String code) {
      return CODES.contains(code);
    }

    /** The codes that are not in the catalogue, in alphabetical order and without repeats. */
    public static List<String> unknown(Collection<String> codes) {
      return codes.stream().filter(code -> !CODES.contains(code)).distinct().sorted().toList();
    }
  }

  /**
   * The roles that may not sign in with a password alone: administration, support and platform. Until
   * a second factor exists for the local accounts (MPC-84), they use the emergency account or an
   * external provider.
   */
  public static final class SecondFactorRoles {
    private static final String PLATFORM_PREFIX = "PLT_";

    private SecondFactorRoles() {}

    public static boolean anyAmong(Collection<String> roles) {
      return roles.stream()
          .anyMatch(role -> role.equals(BaseRole.ADM.name()) || role.startsWith(PLATFORM_PREFIX));
    }
  }
}
