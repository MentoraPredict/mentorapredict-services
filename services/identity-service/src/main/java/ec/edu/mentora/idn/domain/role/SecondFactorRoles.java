package ec.edu.mentora.idn.domain.role;

import java.util.Collection;

/**
 * The roles that may not sign in with a password alone: administration, support and platform. Until
 * a second factor exists for the local accounts (MPC-84), they use the emergency account or an
 * external provider.
 */
public final class SecondFactorRoles {
  private static final String PLATFORM_PREFIX = "PLT_";

  private SecondFactorRoles() {}

  public static boolean anyAmong(Collection<String> roles) {
    return roles.stream()
        .anyMatch(role -> role.equals(BaseRole.ADM.name()) || role.startsWith(PLATFORM_PREFIX));
  }
}
