package ec.edu.mentora.idn.domain.role;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * The permissions a custom role may combine. The same list is published in {@code
 * libs/contracts/identity/permissions-v1.md}; a test keeps both identical.
 */
public final class PermissionCatalogue {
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
