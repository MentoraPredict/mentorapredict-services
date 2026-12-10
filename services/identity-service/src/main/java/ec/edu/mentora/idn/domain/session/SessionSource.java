package ec.edu.mentora.idn.domain.session;

import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.role.CustomRole.BaseRole;
import ec.edu.mentora.idn.domain.role.CustomRole.SecondFactorRoles;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/** The access method that opened a session and how it authenticated the person. */
public record SessionSource(ProviderKind method, List<String> authenticationMethods) {
  private static final List<String> PASSWORD = List.of("pwd");
  private static final String PLATFORM_PREFIX = "PLT_";

  /** The user name and password identity-service keeps. */
  public static final SessionSource OWN_PASSWORD = new SessionSource(ProviderKind.LOCAL, PASSWORD);

  public SessionSource {
    if (method != ProviderKind.LOCAL && method != ProviderKind.KEYCLOAK) {
      throw new IllegalArgumentException("No session is opened with " + method);
    }
    authenticationMethods = List.copyOf(authenticationMethods);
    if (authenticationMethods.isEmpty()) {
      throw new IllegalArgumentException("A sign-in used at least one method");
    }
  }

  /** A sign-in another provider confirmed. One that reports no method asked for a password. */
  public static SessionSource of(ProviderKind method, Collection<String> reported) {
    return new SessionSource(
        method, reported.isEmpty() ? PASSWORD : reported.stream().sorted().toList());
  }

  /** The value of {@code idp} in the tokens of the session. */
  public String identityProvider() {
    return method == ProviderKind.LOCAL ? "propio" : method.name().toLowerCase(Locale.ROOT);
  }

  /**
   * Whether somebody with these roles may hold a session opened this way. A password alone is not
   * enough for the roles that ask for a second factor; another provider answers for its own second
   * factor. Platform roles never go into a session of an institution.
   */
  public boolean admits(Collection<String> roles) {
    return admits(roles, false);
  }

  /**
   * The same, for an installation that may let the administrator in with a local password alone.
   * Support and platform roles are never part of that exception.
   */
  public boolean admits(Collection<String> roles, boolean administratorPassword) {
    if (method == ProviderKind.LOCAL) {
      return !SecondFactorRoles.anyAmong(
          roles.stream()
              .filter(role -> !(administratorPassword && role.equals(BaseRole.ADM.name())))
              .toList());
    }
    return roles.stream().noneMatch(role -> role.startsWith(PLATFORM_PREFIX));
  }
}
