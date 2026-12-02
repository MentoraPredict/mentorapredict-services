package ec.edu.mentora.idn.domain.role;

import java.util.Arrays;
import java.util.Collection;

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
